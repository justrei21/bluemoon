package vn.bluemoon.billing.service;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.dto.ApartmentSummary;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.apartment.service.ApartmentQueryService;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.dto.BillingGenerationResultResponse;
import vn.bluemoon.billing.dto.CollectionPeriodResponse;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.fee.entity.FeeRate;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.service.FeeRateService;
import vn.bluemoon.household.dto.HouseholdSummary;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.service.HouseholdQueryService;
import vn.bluemoon.vehicle.dto.VehicleSummary;
import vn.bluemoon.vehicle.entity.VehicleType;
import vn.bluemoon.vehicle.service.VehicleQueryService;

@Service
public class BillingGenerationTransactionService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final CollectionPeriodRepository collectionPeriodRepository;
    private final BillRepository billRepository;
    private final ApartmentQueryService apartmentQueryService;
    private final HouseholdQueryService householdQueryService;
    private final VehicleQueryService vehicleQueryService;
    private final FeeRateService feeRateService;
    private final AuditLogService auditLogService;
    private final EntityManager entityManager;

    public BillingGenerationTransactionService(
            CollectionPeriodRepository collectionPeriodRepository,
            BillRepository billRepository,
            ApartmentQueryService apartmentQueryService,
            HouseholdQueryService householdQueryService,
            VehicleQueryService vehicleQueryService,
            FeeRateService feeRateService,
            AuditLogService auditLogService,
            EntityManager entityManager) {
        this.collectionPeriodRepository = collectionPeriodRepository;
        this.billRepository = billRepository;
        this.apartmentQueryService = apartmentQueryService;
        this.householdQueryService = householdQueryService;
        this.vehicleQueryService = vehicleQueryService;
        this.feeRateService = feeRateService;
        this.auditLogService = auditLogService;
        this.entityManager = entityManager;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BillingGenerationResultResponse generateOnce(
            int year,
            int month,
            LocalDate requestedDueDate,
            Long actorUserId) {
        LocalDate cutoffDate = LocalDate.of(year, month, 1);
        List<ApartmentSummary> apartments = apartmentQueryService.findAllBillable();
        Map<Long, ApartmentSummary> apartmentsById = apartments.stream()
                .collect(Collectors.toMap(ApartmentSummary::id, apartment -> apartment));
        List<HouseholdSummary> households = householdQueryService.findEffectiveAtDate(cutoffDate);
        Map<Long, List<VehicleSummary>> vehiclesByHousehold = loadVehicles(households, cutoffDate);

        Map<RateKey, FeeRate> effectiveRates = resolveRates(
                households, apartmentsById, vehiclesByHousehold, cutoffDate);
        CollectionPeriod period = getOrCreateAndLockPeriod(year, month, requestedDueDate);

        Set<BillKey> existingKeys = billRepository
                .findAllByCollectionPeriodIdAndStatusNotOrderByIdAsc(period.getId(), BillStatus.CANCELLED)
                .stream()
                .map(bill -> new BillKey(bill.getApartment().getId(), bill.getFeeType().getCode()))
                .collect(Collectors.toCollection(HashSet::new));

        List<Bill> newBills = new ArrayList<>();
        int skippedCount = 0;
        for (HouseholdSummary household : households) {
            ApartmentSummary apartment = apartmentsById.get(household.apartmentId());
            if (apartment == null) {
                throw new IllegalStateException(
                        "Effective household references a non-billable apartment: " + household.apartmentId());
            }

            skippedCount += addBillIfMissing(
                    newBills,
                    existingKeys,
                    period,
                    household,
                    apartment,
                    effectiveRates.get(new RateKey(FeeTypeCode.SERVICE, apartment.type())),
                    FeeTypeCode.SERVICE,
                    null);
            skippedCount += addBillIfMissing(
                    newBills,
                    existingKeys,
                    period,
                    household,
                    apartment,
                    effectiveRates.get(new RateKey(FeeTypeCode.MANAGEMENT, apartment.type())),
                    FeeTypeCode.MANAGEMENT,
                    null);

            List<VehicleSummary> vehicles = vehiclesByHousehold.getOrDefault(household.id(), List.of());
            for (VehicleType vehicleType : VehicleType.values()) {
                List<VehicleSummary> matchingVehicles = vehicles.stream()
                        .filter(vehicle -> vehicle.type() == vehicleType)
                        .sorted(Comparator.comparing(VehicleSummary::plate))
                        .toList();
                if (matchingVehicles.isEmpty()) {
                    continue;
                }

                FeeTypeCode feeTypeCode = vehicleType == VehicleType.MOTORBIKE
                        ? FeeTypeCode.PARKING_MOTORBIKE
                        : FeeTypeCode.PARKING_CAR;
                skippedCount += addBillIfMissing(
                        newBills,
                        existingKeys,
                        period,
                        household,
                        apartment,
                        effectiveRates.get(new RateKey(feeTypeCode, null)),
                        feeTypeCode,
                        matchingVehicles);
            }
        }

        billRepository.saveAll(newBills);
        billRepository.flush();

        Map<String, Object> auditDetails = new LinkedHashMap<>();
        auditDetails.put("year", year);
        auditDetails.put("month", month);
        auditDetails.put("createdCount", newBills.size());
        auditDetails.put("skippedCount", skippedCount);
        auditLogService.log(
                actorUserId,
                "GENERATE_BILLING_PERIOD",
                "CollectionPeriod",
                period.getId(),
                auditDetails);

        CollectionPeriodResponse periodResponse = new CollectionPeriodResponse(
                period.getId(),
                period.getYear().intValue(),
                period.getMonth().intValue(),
                period.getDueDate(),
                period.getCreatedAt());
        return new BillingGenerationResultResponse(periodResponse, newBills.size(), skippedCount, 0, List.of());
    }

    private Map<RateKey, FeeRate> resolveRates(
            List<HouseholdSummary> households,
            Map<Long, ApartmentSummary> apartmentsById,
            Map<Long, List<VehicleSummary>> vehiclesByHousehold,
            LocalDate cutoffDate) {
        Set<ApartmentType> apartmentTypes = new HashSet<>();
        for (HouseholdSummary household : households) {
            ApartmentSummary apartment = apartmentsById.get(household.apartmentId());
            if (apartment == null) {
                throw new IllegalStateException(
                        "Effective household references a non-billable apartment: " + household.apartmentId());
            }
            apartmentTypes.add(apartment.type());
        }

        Map<RateKey, FeeRate> rates = new HashMap<>();
        for (ApartmentType apartmentType : apartmentTypes) {
            addRequiredRate(rates, FeeTypeCode.SERVICE, apartmentType, cutoffDate);
            addRequiredRate(rates, FeeTypeCode.MANAGEMENT, apartmentType, cutoffDate);
        }
        boolean hasMotorbikes = vehiclesByHousehold.values().stream()
                .flatMap(List::stream)
                .anyMatch(vehicle -> vehicle.type() == VehicleType.MOTORBIKE);
        boolean hasCars = vehiclesByHousehold.values().stream()
                .flatMap(List::stream)
                .anyMatch(vehicle -> vehicle.type() == VehicleType.CAR);
        if (hasMotorbikes) {
            addRequiredRate(rates, FeeTypeCode.PARKING_MOTORBIKE, null, cutoffDate);
        }
        if (hasCars) {
            addRequiredRate(rates, FeeTypeCode.PARKING_CAR, null, cutoffDate);
        }
        return rates;
    }

    private void addRequiredRate(
            Map<RateKey, FeeRate> rates,
            FeeTypeCode feeTypeCode,
            ApartmentType apartmentType,
            LocalDate cutoffDate) {
        FeeRate rate = feeRateService.findEffectiveRate(feeTypeCode, apartmentType, cutoffDate)
                .orElseThrow(() -> new BusinessRuleException(
                        "No effective " + feeTypeCode + " fee rate for " + apartmentType
                                + " at " + cutoffDate));
        rates.put(new RateKey(feeTypeCode, apartmentType), rate);
    }

    private Map<Long, List<VehicleSummary>> loadVehicles(
            List<HouseholdSummary> households,
            LocalDate cutoffDate) {
        List<Long> householdIds = households.stream().map(HouseholdSummary::id).toList();
        return vehicleQueryService.findEffectiveByHouseholdIdsAtDate(householdIds, cutoffDate).stream()
                .collect(Collectors.groupingBy(VehicleSummary::householdId));
    }

    private CollectionPeriod getOrCreateAndLockPeriod(
            int year,
            int month,
            LocalDate requestedDueDate) {
        short periodYear = (short) year;
        byte periodMonth = (byte) month;
        CollectionPeriod period = collectionPeriodRepository
                .findByYearAndMonthForUpdate(periodYear, periodMonth)
                .orElseGet(() -> {
                    CollectionPeriod created = new CollectionPeriod();
                    created.setYear(periodYear);
                    created.setMonth(periodMonth);
                    created.setDueDate(requestedDueDate);
                    collectionPeriodRepository.saveAndFlush(created);
                    return collectionPeriodRepository
                            .findByYearAndMonthForUpdate(periodYear, periodMonth)
                            .orElseThrow(() -> new IllegalStateException(
                                    "Collection period disappeared after it was created"));
                });
        return period;
    }

    private int addBillIfMissing(
            List<Bill> newBills,
            Set<BillKey> existingKeys,
            CollectionPeriod period,
            HouseholdSummary household,
            ApartmentSummary apartment,
            FeeRate rate,
            FeeTypeCode feeTypeCode,
            List<VehicleSummary> vehicles) {
        if (rate == null) {
            throw new IllegalStateException("Missing resolved fee rate for " + feeTypeCode);
        }
        BillKey key = new BillKey(apartment.id(), feeTypeCode);
        if (existingKeys.contains(key)) {
            return 1;
        }

        BigDecimal unitPrice = rate.getUnitPrice().setScale(2, RoundingMode.HALF_UP);
        BigDecimal area = vehicles == null ? apartment.area() : null;
        int vehicleCount = vehicles == null ? 0 : vehicles.size();
        BigDecimal amount = vehicles == null
                ? BillingAmountCalculator.forArea(area, unitPrice)
                : BillingAmountCalculator.forVehicles(vehicleCount, unitPrice);
        if (amount.compareTo(ZERO) <= 0) {
            throw new IllegalStateException("Generated bill amount must be greater than zero");
        }

        Bill bill = new Bill();
        bill.setHousehold(entityManager.getReference(Household.class, household.id()));
        bill.setApartment(entityManager.getReference(Apartment.class, apartment.id()));
        bill.setCollectionPeriod(period);
        bill.setFeeType(rate.getFeeType());
        bill.setFeeRate(rate);
        bill.setAmount(amount);
        bill.setStatus(BillStatus.UNPAID);
        bill.setDueDate(period.getDueDate());
        bill.setApartmentCode(apartment.code());
        bill.setUnitPrice(unitPrice);
        bill.setArea(area);
        if (vehicles != null) {
            bill.setVehicleCount(vehicleCount);
            bill.setVehiclePlates(vehicles.stream()
                    .map(VehicleSummary::plate)
                    .collect(Collectors.joining(", ")));
        }
        newBills.add(bill);
        existingKeys.add(key);
        return 0;
    }

    private record RateKey(
            FeeTypeCode feeTypeCode,
            ApartmentType apartmentType) {
    }

    private record BillKey(Long apartmentId, FeeTypeCode feeTypeCode) {
    }
}

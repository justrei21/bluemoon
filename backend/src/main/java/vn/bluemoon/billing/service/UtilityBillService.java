package vn.bluemoon.billing.service;

import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.dto.ApartmentSummary;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.service.ApartmentQueryService;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.dto.UtilityBatchPreviewResponse;
import vn.bluemoon.billing.dto.UtilityBillBatchRequest;
import vn.bluemoon.billing.dto.UtilityBillItemRequest;
import vn.bluemoon.billing.dto.UtilityBillSingleRequest;
import vn.bluemoon.billing.dto.UtilityPreviewRowResponse;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.fee.dto.FeeTypeResponse;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.service.FeeRateService;
import vn.bluemoon.household.dto.HouseholdSummary;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.service.HouseholdQueryService;

@Service
public class UtilityBillService {

    private final UtilityBillValidationService validationService;
    private final CollectionPeriodRepository collectionPeriodRepository;
    private final BillRepository billRepository;
    private final ApartmentQueryService apartmentQueryService;
    private final HouseholdQueryService householdQueryService;
    private final FeeRateService feeRateService;
    private final BillingService billingService;
    private final AuditLogService auditLogService;
    private final EntityManager entityManager;

    public UtilityBillService(
            UtilityBillValidationService validationService,
            CollectionPeriodRepository collectionPeriodRepository,
            BillRepository billRepository,
            ApartmentQueryService apartmentQueryService,
            HouseholdQueryService householdQueryService,
            FeeRateService feeRateService,
            BillingService billingService,
            AuditLogService auditLogService,
            EntityManager entityManager) {
        this.validationService = validationService;
        this.collectionPeriodRepository = collectionPeriodRepository;
        this.billRepository = billRepository;
        this.apartmentQueryService = apartmentQueryService;
        this.householdQueryService = householdQueryService;
        this.feeRateService = feeRateService;
        this.billingService = billingService;
        this.auditLogService = auditLogService;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public UtilityBatchPreviewResponse preview(UtilityBillBatchRequest request) {
        return validationService.preview(request.year(), request.month(), request.items());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<BillResponse> createBatch(UtilityBillBatchRequest request, Long actorUserId) {
        return createBatch(request, actorUserId, "CREATE_UTILITY_BILL_BATCH");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BillResponse createSingle(UtilityBillSingleRequest request, Long actorUserId) {
        UtilityBillBatchRequest batch = new UtilityBillBatchRequest(
                request.year(),
                request.month(),
                request.dueDate(),
                List.of(new UtilityBillItemRequest(
                        request.apartmentCode(),
                        request.feeTypeCode(),
                        request.amount(),
                        request.usageQuantity(),
                        request.providerNoticeCode())));
        return createBatch(batch, actorUserId, "CREATE_UTILITY_BILL").get(0);
    }

    private List<BillResponse> createBatch(
            UtilityBillBatchRequest request,
            Long actorUserId,
            String auditAction) {
        CollectionPeriod period = getOrCreateAndLockPeriod(request);
        UtilityBatchPreviewResponse validation = validationService.preview(
                request.year(), request.month(), request.items());
        requireValidBatch(validation);

        LocalDate cutoffDate = LocalDate.of(request.year(), request.month(), 1);
        Map<String, ApartmentSummary> apartmentsByCode = apartmentQueryService.findAllBillable().stream()
                .collect(java.util.stream.Collectors.toMap(ApartmentSummary::code, apartment -> apartment));
        Map<Long, HouseholdSummary> householdsByApartment = householdQueryService
                .findEffectiveAtDate(cutoffDate)
                .stream()
                .collect(java.util.stream.Collectors.toMap(HouseholdSummary::apartmentId, household -> household));
        Map<FeeTypeCode, Long> feeTypeIds = feeRateService.listFeeTypes().stream()
                .collect(java.util.stream.Collectors.toMap(FeeTypeResponse::code, FeeTypeResponse::id));

        List<Bill> bills = new ArrayList<>(request.items().size());
        for (UtilityBillItemRequest item : request.items()) {
            ApartmentSummary apartment = apartmentsByCode.get(item.apartmentCode().trim());
            HouseholdSummary household = householdsByApartment.get(apartment.id());
            Long feeTypeId = feeTypeIds.get(item.feeTypeCode().toFeeTypeCode());
            if (feeTypeId == null) {
                throw new ResourceNotFoundException(
                        "Utility fee type is not configured: " + item.feeTypeCode());
            }

            Bill bill = new Bill();
            bill.setHousehold(entityManager.getReference(Household.class, household.id()));
            bill.setApartment(entityManager.getReference(Apartment.class, apartment.id()));
            bill.setCollectionPeriod(period);
            bill.setFeeType(entityManager.getReference(FeeType.class, feeTypeId));
            bill.setAmount(item.amount().setScale(2));
            bill.setStatus(BillStatus.UNPAID);
            bill.setDueDate(period.getDueDate());
            bill.setApartmentCode(apartment.code());
            bill.setUsageQuantity(item.usageQuantity() == null
                    ? null
                    : item.usageQuantity().setScale(2));
            bill.setProviderNoticeCode(normalize(item.providerNoticeCode()));
            bills.add(bill);
        }

        List<Bill> savedBills = billRepository.saveAll(bills);
        billRepository.flush();
        writeAudit(actorUserId, period, savedBills, auditAction);
        return savedBills.stream().map(bill -> billingService.getBill(bill.getId())).toList();
    }

    private CollectionPeriod getOrCreateAndLockPeriod(UtilityBillBatchRequest request) {
        short year = request.year().shortValue();
        byte month = request.month().byteValue();
        return collectionPeriodRepository.findByYearAndMonthForUpdate(year, month)
                .orElseGet(() -> {
                    CollectionPeriod created = new CollectionPeriod();
                    created.setYear(year);
                    created.setMonth(month);
                    created.setDueDate(request.dueDate());
                    collectionPeriodRepository.saveAndFlush(created);
                    return collectionPeriodRepository.findByYearAndMonthForUpdate(year, month)
                            .orElseThrow(() -> new IllegalStateException(
                                    "Collection period disappeared after it was created"));
                });
    }

    private void requireValidBatch(UtilityBatchPreviewResponse preview) {
        if (preview.allValid()) {
            return;
        }
        List<String> errors = preview.rows().stream()
                .filter(row -> !row.valid())
                .flatMap(row -> row.errors().stream().map(error -> "Dòng " + row.rowNumber() + ": " + error))
                .toList();
        String message = String.join("; ", errors);
        if (errors.stream().anyMatch(UtilityBillService::isConflictError)) {
            throw new ConflictException(message);
        }
        if (errors.stream().anyMatch(UtilityBillService::isNotFoundError)) {
            throw new ResourceNotFoundException(message);
        }
        throw new BusinessRuleException(message);
    }

    private void writeAudit(
            Long actorUserId,
            CollectionPeriod period,
            List<Bill> bills,
            String auditAction) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("year", period.getYear().intValue());
        details.put("month", period.getMonth().intValue());
        details.put("billIds", bills.stream().map(Bill::getId).toList());
        auditLogService.log(
                actorUserId,
                auditAction,
                "CollectionPeriod",
                period.getId(),
                details);
    }

    private static boolean isConflictError(String error) {
        return error.contains("Trùng căn hộ") || error.contains("đã tồn tại");
    }

    private static boolean isNotFoundError(String error) {
        return error.contains("Không tìm thấy căn hộ") || error.contains("không có hộ hiệu lực");
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

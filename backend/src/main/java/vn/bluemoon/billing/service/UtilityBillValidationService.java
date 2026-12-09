package vn.bluemoon.billing.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import vn.bluemoon.apartment.dto.ApartmentSummary;
import vn.bluemoon.apartment.service.ApartmentQueryService;
import vn.bluemoon.billing.dto.UtilityBatchPreviewResponse;
import vn.bluemoon.billing.dto.UtilityBillItemRequest;
import vn.bluemoon.billing.dto.UtilityFeeTypeCode;
import vn.bluemoon.billing.dto.UtilityPreviewRowResponse;
import vn.bluemoon.billing.entity.Bill;
import vn.bluemoon.billing.entity.BillStatus;
import vn.bluemoon.billing.entity.CollectionPeriod;
import vn.bluemoon.billing.repository.BillRepository;
import vn.bluemoon.billing.repository.CollectionPeriodRepository;
import vn.bluemoon.fee.dto.FeeTypeResponse;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.service.FeeRateService;
import vn.bluemoon.household.dto.HouseholdSummary;
import vn.bluemoon.household.service.HouseholdQueryService;

@Service
public class UtilityBillValidationService {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999.99");
    private static final BigDecimal MAX_USAGE = new BigDecimal("9999999999999.99");

    private final ApartmentQueryService apartmentQueryService;
    private final HouseholdQueryService householdQueryService;
    private final CollectionPeriodRepository collectionPeriodRepository;
    private final BillRepository billRepository;
    private final FeeRateService feeRateService;

    public UtilityBillValidationService(
            ApartmentQueryService apartmentQueryService,
            HouseholdQueryService householdQueryService,
            CollectionPeriodRepository collectionPeriodRepository,
            BillRepository billRepository,
            FeeRateService feeRateService) {
        this.apartmentQueryService = apartmentQueryService;
        this.householdQueryService = householdQueryService;
        this.collectionPeriodRepository = collectionPeriodRepository;
        this.billRepository = billRepository;
        this.feeRateService = feeRateService;
    }

    public UtilityBatchPreviewResponse preview(
            int year,
            int month,
            List<UtilityBillItemRequest> items) {
        LocalDate cutoffDate = LocalDate.of(year, month, 1);
        Map<String, ApartmentSummary> apartmentsByCode = apartmentQueryService.findAllBillable().stream()
                .collect(Collectors.toMap(ApartmentSummary::code, apartment -> apartment));
        Map<Long, HouseholdSummary> householdsByApartment = householdQueryService
                .findEffectiveAtDate(cutoffDate)
                .stream()
                .collect(Collectors.toMap(HouseholdSummary::apartmentId, household -> household));
        Set<FeeTypeCode> configuredFeeTypes = feeRateService.listFeeTypes().stream()
                .map(FeeTypeResponse::code)
                .collect(Collectors.toSet());

        CollectionPeriod period = collectionPeriodRepository.findByYearAndMonth((short) year, (byte) month)
                .orElse(null);
        Set<BillKey> existingBills = period == null
                ? Set.of()
                : billRepository.findAllByCollectionPeriodIdAndStatusNotOrderByIdAsc(
                                period.getId(), BillStatus.CANCELLED)
                        .stream()
                        .map(bill -> new BillKey(bill.getApartment().getId(), bill.getFeeType().getCode()))
                        .collect(Collectors.toSet());

        Map<BillKey, Integer> occurrences = new HashMap<>();
        for (UtilityBillItemRequest item : items) {
            if (item != null && item.feeTypeCode() != null && item.apartmentCode() != null) {
                ApartmentSummary apartment = apartmentsByCode.get(item.apartmentCode().trim());
                if (apartment != null) {
                    BillKey key = new BillKey(apartment.id(), item.feeTypeCode().toFeeTypeCode());
                    occurrences.merge(key, 1, Integer::sum);
                }
            }
        }

        List<UtilityPreviewRowResponse> rows = new ArrayList<>(items.size());
        int validCount = 0;
        for (int index = 0; index < items.size(); index++) {
            UtilityBillItemRequest item = items.get(index);
            List<String> errors = validateItem(
                    item,
                    apartmentsByCode,
                    householdsByApartment,
                    configuredFeeTypes,
                    existingBills,
                    occurrences);
            boolean valid = errors.isEmpty();
            if (valid) {
                validCount++;
            }
            rows.add(new UtilityPreviewRowResponse(
                    index + 1,
                    item == null ? null : item.apartmentCode(),
                    item == null ? null : item.feeTypeCode(),
                    item == null ? null : item.amount(),
                    valid,
                    errors));
        }
        return new UtilityBatchPreviewResponse(
                validCount,
                rows.size() - validCount,
                validCount == rows.size(),
                rows);
    }

    private List<String> validateItem(
            UtilityBillItemRequest item,
            Map<String, ApartmentSummary> apartmentsByCode,
            Map<Long, HouseholdSummary> householdsByApartment,
            Set<FeeTypeCode> configuredFeeTypes,
            Set<BillKey> existingBills,
            Map<BillKey, Integer> occurrences) {
        List<String> errors = new ArrayList<>();
        if (item == null) {
            return List.of("Dòng dữ liệu không hợp lệ");
        }

        String apartmentCode = item.apartmentCode() == null ? "" : item.apartmentCode().trim();
        if (apartmentCode.isEmpty()) {
            errors.add("Mã căn hộ không được để trống");
        }
        ApartmentSummary apartment = apartmentCode.isEmpty() ? null : apartmentsByCode.get(apartmentCode);
        if (!apartmentCode.isEmpty() && apartment == null) {
            errors.add("Không tìm thấy căn hộ hoặc căn hộ không đủ điều kiện thu phí");
        }
        if (apartment != null && !householdsByApartment.containsKey(apartment.id())) {
            errors.add("Căn hộ không có hộ hiệu lực tại ngày đầu kỳ");
        }

        if (item.feeTypeCode() == null) {
            errors.add("Loại tiện ích không được để trống");
        } else if (!configuredFeeTypes.contains(item.feeTypeCode().toFeeTypeCode())) {
            errors.add("Loại phí tiện ích chưa được cấu hình");
        }
        if (item.amount() == null || item.amount().compareTo(BigDecimal.ZERO) <= 0) {
            errors.add("Số tiền phải lớn hơn 0");
        } else if (item.amount().stripTrailingZeros().scale() > 2
                || item.amount().compareTo(MAX_AMOUNT) > 0) {
            errors.add("Số tiền tối đa 13 chữ số nguyên và 2 chữ số thập phân");
        }
        if (item.usageQuantity() != null
                && (item.usageQuantity().compareTo(BigDecimal.ZERO) < 0
                        || item.usageQuantity().stripTrailingZeros().scale() > 2
                        || item.usageQuantity().compareTo(MAX_USAGE) > 0)) {
            errors.add("Sản lượng phải không âm và có tối đa 2 chữ số thập phân");
        }
        if (item.providerNoticeCode() != null && item.providerNoticeCode().length() > 100) {
            errors.add("Mã thông báo nhà cung cấp tối đa 100 ký tự");
        }

        if (apartment != null && item.feeTypeCode() != null) {
            BillKey key = new BillKey(apartment.id(), item.feeTypeCode().toFeeTypeCode());
            if (occurrences.getOrDefault(key, 0) > 1) {
                errors.add("Trùng căn hộ và loại phí trong cùng lô");
            }
            if (existingBills.contains(key)) {
                errors.add("Khoản thu cùng loại đã tồn tại trong kỳ");
            }
        }
        return errors;
    }

    private record BillKey(Long apartmentId, FeeTypeCode feeTypeCode) {
    }
}

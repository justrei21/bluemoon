package vn.bluemoon.fee.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.fee.dto.CreateFeeRateRequest;
import vn.bluemoon.fee.dto.FeeRateResponse;
import vn.bluemoon.fee.dto.FeeTypeResponse;
import vn.bluemoon.fee.entity.FeeRate;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeRateRepository;
import vn.bluemoon.fee.repository.FeeTypeRepository;

@Service
public class FeeRateService {

    private static final BigDecimal MOTORBIKE_PRICE = new BigDecimal("70000.00");
    private static final BigDecimal CAR_PRICE = new BigDecimal("1200000.00");
    private static final BigDecimal SERVICE_MIN = new BigDecimal("2500.00");
    private static final BigDecimal SERVICE_MAX = new BigDecimal("16500.00");
    private static final BigDecimal MANAGEMENT_MIN = new BigDecimal("7000.00");

    private final FeeTypeRepository feeTypeRepository;
    private final FeeRateRepository feeRateRepository;
    private final AuditLogService auditLogService;

    public FeeRateService(
            FeeTypeRepository feeTypeRepository,
            FeeRateRepository feeRateRepository,
            AuditLogService auditLogService) {
        this.feeTypeRepository = feeTypeRepository;
        this.feeRateRepository = feeRateRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<FeeTypeResponse> listFeeTypes() {
        return feeTypeRepository.findAllByOrderByIdAsc().stream()
                .map(this::toFeeTypeResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<FeeRateResponse> listFeeRates(
            FeeTypeCode feeTypeCode,
            ApartmentType apartmentType,
            LocalDate effectiveAt,
            Pageable pageable) {
        return feeRateRepository.findFeeRateHistory(
                feeTypeCode,
                apartmentType,
                effectiveAt,
                pageable).map(this::toFeeRateResponse);
    }

    @Transactional(readOnly = true)
    public Optional<FeeRate> findEffectiveRate(
            FeeTypeCode feeTypeCode,
            ApartmentType apartmentType,
            LocalDate cutoffDate) {
        Objects.requireNonNull(feeTypeCode, "feeTypeCode must not be null");
        Objects.requireNonNull(cutoffDate, "cutoffDate must not be null");

        return feeTypeRepository.findByCode(feeTypeCode)
                .map(feeType -> feeRateRepository.findEffectiveByFeeTypeIdAtDate(
                        feeType.getId(), cutoffDate))
                .flatMap(rates -> rates.stream()
                        .filter(rate -> rate.getApartmentType() == apartmentType)
                        .findFirst()
                        .or(() -> rates.stream()
                                .filter(rate -> rate.getApartmentType() == null)
                                .findFirst()));
    }

    @Transactional
    public FeeRateResponse createFeeRate(Long actorUserId, CreateFeeRateRequest request) {
        FeeType feeType = feeTypeRepository.findByCode(request.feeTypeCode())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Fee type not found: " + request.feeTypeCode()));

        validateEffectiveFrom(request.effectiveFrom());
        if (request.unitPrice().stripTrailingZeros().scale() > 2) {
            throw new BusinessRuleException("unitPrice must have no more than two decimal places");
        }
        BigDecimal unitPrice = request.unitPrice().setScale(2);
        validateRate(feeType.getCode(), request.apartmentType(), unitPrice);

        if (feeRateRepository.existsByFeeTypeIdAndApartmentTypeAndEffectiveFrom(
                feeType.getId(), request.apartmentType(), request.effectiveFrom())) {
            throw new ConflictException("Fee rate already exists for this fee type and effective month");
        }

        FeeRate feeRate = new FeeRate();
        feeRate.setFeeType(feeType);
        feeRate.setApartmentType(request.apartmentType());
        feeRate.setUnitPrice(unitPrice);
        feeRate.setEffectiveFrom(request.effectiveFrom());
        FeeRate saved = feeRateRepository.save(feeRate);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("feeTypeCode", feeType.getCode().name());
        detail.put("apartmentType", request.apartmentType() == null ? null : request.apartmentType().name());
        detail.put("unitPrice", unitPrice);
        detail.put("effectiveFrom", request.effectiveFrom().toString());
        auditLogService.log(actorUserId, "CREATE_FEE_RATE", "FeeRate", saved.getId(), detail);

        return toFeeRateResponse(saved);
    }

    private void validateEffectiveFrom(LocalDate effectiveFrom) {
        if (effectiveFrom.getDayOfMonth() != 1) {
            throw new BusinessRuleException("effectiveFrom must be the first day of a month");
        }
    }

    private void validateRate(
            FeeTypeCode code,
            ApartmentType apartmentType,
            BigDecimal unitPrice) {
        if (code == FeeTypeCode.SERVICE
                && (unitPrice.compareTo(SERVICE_MIN) < 0 || unitPrice.compareTo(SERVICE_MAX) > 0)) {
            throw new BusinessRuleException("SERVICE unit price must be between 2500 and 16500");
        }
        if (code == FeeTypeCode.MANAGEMENT && unitPrice.compareTo(MANAGEMENT_MIN) < 0) {
            throw new BusinessRuleException("MANAGEMENT unit price must be at least 7000");
        }
        if (code == FeeTypeCode.PARKING_MOTORBIKE) {
            if (apartmentType != null) {
                throw new BusinessRuleException("Parking rates cannot be assigned to an apartment type");
            }
            if (unitPrice.compareTo(MOTORBIKE_PRICE) != 0) {
                throw new BusinessRuleException("PARKING_MOTORBIKE unit price must be 70000");
            }
        }
        if (code == FeeTypeCode.PARKING_CAR) {
            if (apartmentType != null) {
                throw new BusinessRuleException("Parking rates cannot be assigned to an apartment type");
            }
            if (unitPrice.compareTo(CAR_PRICE) != 0) {
                throw new BusinessRuleException("PARKING_CAR unit price must be 1200000");
            }
        }
    }

    private FeeTypeResponse toFeeTypeResponse(FeeType feeType) {
        return new FeeTypeResponse(feeType.getId(), feeType.getCode(), feeType.getName());
    }

    private FeeRateResponse toFeeRateResponse(FeeRate feeRate) {
        return new FeeRateResponse(
                feeRate.getId(),
                feeRate.getFeeType().getId(),
                feeRate.getFeeType().getCode(),
                feeRate.getApartmentType(),
                feeRate.getUnitPrice(),
                feeRate.getEffectiveFrom(),
                feeRate.getCreatedAt());
    }
}

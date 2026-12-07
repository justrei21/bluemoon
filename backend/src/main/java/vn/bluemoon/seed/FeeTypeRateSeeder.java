package vn.bluemoon.seed;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.fee.entity.FeeRate;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeRateRepository;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.seed.BuildingSeedProperties.FeeRateItem;
import vn.bluemoon.seed.BuildingSeedProperties.FeeTypeItem;

/**
 * Idempotently seeds the 7 fee types and 8 initial fee rates without updating existing records.
 */
@Component
public class FeeTypeRateSeeder {

    private final BuildingSeedProperties properties;
    private final FeeTypeRepository feeTypeRepository;
    private final FeeRateRepository feeRateRepository;

    public FeeTypeRateSeeder(
            BuildingSeedProperties properties,
            FeeTypeRepository feeTypeRepository,
            FeeRateRepository feeRateRepository) {
        this.properties = properties;
        this.feeTypeRepository = feeTypeRepository;
        this.feeRateRepository = feeRateRepository;
    }

    @Transactional
    public void seedFeeTypesAndRates() {
        Map<FeeTypeCode, FeeType> feeTypesByCode = new EnumMap<>(FeeTypeCode.class);

        for (FeeTypeItem item : properties.getFeeTypes()) {
            if (!feeTypeRepository.existsByCode(item.getCode())) {
                FeeType feeType = new FeeType();
                feeType.setCode(item.getCode());
                feeType.setName(item.getName().trim());
                FeeType saved = feeTypeRepository.save(feeType);
                feeTypesByCode.put(saved.getCode(), saved);
            }
        }

        LocalDate effectiveFrom = properties.getEffectiveFrom();
        for (FeeRateItem item : properties.getFeeRates()) {
            FeeType feeType = feeTypesByCode.computeIfAbsent(
                    item.getFeeTypeCode(),
                    code -> feeTypeRepository.findByCode(code)
                            .orElseThrow(() -> new IllegalStateException(
                                    "FeeType not found while seeding FeeRate: " + code)));

            boolean exists = feeRateRepository.existsByFeeTypeIdAndApartmentTypeAndEffectiveFrom(
                    feeType.getId(),
                    item.getApartmentType(),
                    effectiveFrom);
            if (!exists) {
                FeeRate rate = new FeeRate();
                rate.setFeeType(feeType);
                rate.setApartmentType(item.getApartmentType());
                rate.setUnitPrice(item.getUnitPrice());
                rate.setEffectiveFrom(effectiveFrom);
                feeRateRepository.save(rate);
            }
        }
    }
}

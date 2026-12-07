package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.ApartmentType;
import vn.bluemoon.fee.entity.FeeRate;
import vn.bluemoon.fee.entity.FeeType;
import vn.bluemoon.fee.entity.FeeTypeCode;
import vn.bluemoon.fee.repository.FeeRateRepository;
import vn.bluemoon.fee.repository.FeeTypeRepository;
import vn.bluemoon.support.AbstractIntegrationTest;

@Transactional
class FeeRateRepositoryIT extends AbstractIntegrationTest {

    private static final LocalDate CUTOFF = LocalDate.of(2023, 6, 1);

    @Autowired private EntityManager entityManager;
    @Autowired private FeeTypeRepository feeTypeRepository;
    @Autowired private FeeRateRepository feeRateRepository;

    @Test
    void findEffectiveByFeeTypeIdAtDate_returnsOrderedPastAndCurrentRatesIncludingGeneralAndSpecific() {
        FeeType serviceType = feeTypeRepository.findByCode(FeeTypeCode.SERVICE).orElseGet(() -> {
            FeeType ft = new FeeType();
            ft.setCode(FeeTypeCode.SERVICE);
            ft.setName("Phi dich vu");
            return feeTypeRepository.save(ft);
        });

        FeeRate r2020General = saveRate(serviceType, null, "9000.00", LocalDate.of(2020, 1, 1));
        FeeRate r2021Standard = saveRate(serviceType, ApartmentType.STANDARD, "10000.00", LocalDate.of(2021, 5, 1));
        FeeRate r2023OnDGeneral = saveRate(serviceType, null, "11000.00", CUTOFF);
        FeeRate r2023OnDStandard = saveRate(serviceType, ApartmentType.STANDARD, "12000.00", CUTOFF);
        FeeRate r2024Future = saveRate(serviceType, ApartmentType.STANDARD, "15000.00", LocalDate.of(2024, 1, 1));

        Set<Long> createdIds = Set.of(
                r2020General.getId(),
                r2021Standard.getId(),
                r2023OnDGeneral.getId(),
                r2023OnDStandard.getId(),
                r2024Future.getId()
        );

        entityManager.flush();
        entityManager.clear();

        List<Long> matchedTestIds = feeRateRepository.findEffectiveByFeeTypeIdAtDate(serviceType.getId(), CUTOFF)
                .stream()
                .map(FeeRate::getId)
                .filter(createdIds::contains)
                .toList();

        assertThat(matchedTestIds)
                .containsExactly(
                        r2023OnDStandard.getId(),
                        r2023OnDGeneral.getId(),
                        r2021Standard.getId(),
                        r2020General.getId()
                )
                .doesNotContain(r2024Future.getId());

        assertThat(feeRateRepository.existsByFeeTypeIdAndApartmentTypeAndEffectiveFrom(
                serviceType.getId(), null, CUTOFF)).isTrue();
        assertThat(feeRateRepository.existsByFeeTypeIdAndApartmentTypeKeyAndEffectiveFrom(
                serviceType.getId(), "ALL", CUTOFF)).isTrue();
        assertThat(feeRateRepository.existsByFeeTypeIdAndApartmentTypeAndEffectiveFrom(
                serviceType.getId(), ApartmentType.STANDARD, CUTOFF)).isTrue();
        assertThat(feeRateRepository.existsByFeeTypeIdAndApartmentTypeAndEffectiveFrom(
                serviceType.getId(), ApartmentType.KIOT, CUTOFF)).isFalse();
    }

    private FeeRate saveRate(
            FeeType feeType, ApartmentType apartmentType, String price, LocalDate effectiveFrom) {
        FeeRate rate = new FeeRate();
        rate.setFeeType(feeType);
        rate.setApartmentType(apartmentType);
        rate.setUnitPrice(new BigDecimal(price));
        rate.setEffectiveFrom(effectiveFrom);
        return feeRateRepository.save(rate);
    }
}

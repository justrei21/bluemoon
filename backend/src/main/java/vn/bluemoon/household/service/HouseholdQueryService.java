package vn.bluemoon.household.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.apartment.entity.ApartmentStatus;
import vn.bluemoon.household.dto.HouseholdSummary;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.entity.Resident;

/**
 * Read-only query service for resolving households effective on a billing cutoff date
 * and active household projections per apartment.
 */
@Service
@Transactional(readOnly = true)
public class HouseholdQueryService {

    public record ActiveHouseholdRef(Long id, String code) {}

    private final HouseholdRepository householdRepository;

    public HouseholdQueryService(HouseholdRepository householdRepository) {
        this.householdRepository = householdRepository;
    }

    /**
     * Returns at most one effective household per eligible apartment on {@code cutoffDate}.
     * Excludes {@code NOT_HANDED_OVER} and soft-deleted apartments; does not filter by household status.
     * When multiple households overlap on the same apartment, chooses max {@code startDate}, then max {@code id}.
     */
    public List<HouseholdSummary> findEffectiveAtDate(LocalDate cutoffDate) {
        Objects.requireNonNull(cutoffDate, "cutoffDate must not be null");

        List<Household> candidates = householdRepository.findAllEffectiveAtDate(cutoffDate);
        Map<Long, Household> winnersByApartmentId = new LinkedHashMap<>();

        for (Household candidate : candidates) {
            if (!isEligibleApartment(candidate.getApartment())) {
                continue;
            }
            Long apartmentId = candidate.getApartment().getId();
            Household existing = winnersByApartmentId.get(apartmentId);
            if (existing == null || isHigherPriority(candidate, existing)) {
                winnersByApartmentId.put(apartmentId, candidate);
            }
        }

        return winnersByApartmentId.values().stream()
                .map(HouseholdQueryService::toSummary)
                .toList();
    }

    /**
     * Returns the winning effective household for a single apartment on {@code cutoffDate},
     * applying the exact same apartment eligibility filter and tie-breaker as {@link #findEffectiveAtDate}.
     */
    public Optional<HouseholdSummary> findEffectiveByApartmentIdAtDate(
            Long apartmentId, LocalDate cutoffDate) {
        Objects.requireNonNull(cutoffDate, "cutoffDate must not be null");
        if (apartmentId == null) {
            return Optional.empty();
        }

        List<Household> candidates = householdRepository.findEffectiveByApartmentIdAtDate(
                apartmentId, cutoffDate);
        Household winner = null;
        for (Household candidate : candidates) {
            if (!isEligibleApartment(candidate.getApartment())) {
                continue;
            }
            if (winner == null || isHigherPriority(candidate, winner)) {
                winner = candidate;
            }
        }
        return Optional.ofNullable(winner).map(HouseholdQueryService::toSummary);
    }

    public Optional<HouseholdSummary> findById(Long householdId) {
        if (householdId == null) {
            return Optional.empty();
        }
        return householdRepository.findByIdAndDeletedFalse(householdId)
                .map(HouseholdQueryService::toSummary);
    }

    public boolean hasActiveHousehold(Long apartmentId) {
        if (apartmentId == null) {
            return false;
        }
        return householdRepository
                .findByApartmentIdAndStatusAndDeletedFalse(apartmentId, HouseholdStatus.ACTIVE)
                .isPresent();
    }

    public Map<Long, ActiveHouseholdRef> findActiveByApartmentIds(Collection<Long> apartmentIds) {
        if (apartmentIds == null || apartmentIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, ActiveHouseholdRef> result = new LinkedHashMap<>();
        for (Household household : householdRepository.findAllActiveByApartmentIdIn(apartmentIds)) {
            result.put(
                    household.getApartment().getId(),
                    new ActiveHouseholdRef(household.getId(), household.getCode()));
        }
        return result;
    }

    @Transactional
    public Optional<Household> findEntityByIdForUpdate(Long householdId) {
        if (householdId == null) {
            return Optional.empty();
        }
        return householdRepository.findByIdForUpdate(householdId);
    }

    private static boolean isEligibleApartment(Apartment apartment) {
        return apartment != null
                && !apartment.isDeleted()
                && apartment.getStatus() != ApartmentStatus.NOT_HANDED_OVER;
    }

    private static boolean isHigherPriority(Household candidate, Household current) {
        int dateComparison = candidate.getStartDate().compareTo(current.getStartDate());
        if (dateComparison != 0) {
            return dateComparison > 0;
        }
        return candidate.getId() > current.getId();
    }

    private static HouseholdSummary toSummary(Household household) {
        Apartment apartment = household.getApartment();
        Resident head = household.getHeadResident();
        return new HouseholdSummary(
                household.getId(),
                apartment.getCode(),
                apartment.getId(),
                head != null ? head.getFullName() : null);
    }
}

package vn.bluemoon.resident.service;

import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.resident.entity.Gender;
import vn.bluemoon.resident.entity.ResidenceType;
import vn.bluemoon.resident.entity.ResidencyChange;
import vn.bluemoon.resident.entity.ResidencyChangeType;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.repository.ResidencyChangeRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.user.entity.User;

/**
 * Module-scoped collaborator inside {@code resident} providing resident creation,
 * ordered pessimistic locking, member listing, and residency-change recording for {@code household}.
 */
@Service
public class ResidentHouseholdSupportService {

    public static final String DEFAULT_HEAD_RELATIONSHIP = "Chủ hộ";

    private final ResidentRepository residentRepository;
    private final ResidencyChangeRepository residencyChangeRepository;
    private final EntityManager entityManager;

    public ResidentHouseholdSupportService(
            ResidentRepository residentRepository,
            ResidencyChangeRepository residencyChangeRepository,
            EntityManager entityManager) {
        this.residentRepository = residentRepository;
        this.residencyChangeRepository = residencyChangeRepository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public boolean existsByIdentityNumber(String identityNumber) {
        String normalized = normalizeOptional(identityNumber);
        return normalized != null && residentRepository.existsByIdentityNumber(normalized);
    }

    @Transactional
    public Resident createInitialHeadResident(
            Household household,
            String fullName,
            LocalDate dateOfBirth,
            Gender gender,
            String identityNumber,
            String phone,
            String relationshipToHead,
            ResidenceType residenceType) {
        Objects.requireNonNull(household, "household must not be null");
        Objects.requireNonNull(fullName, "fullName must not be null");
        Objects.requireNonNull(dateOfBirth, "dateOfBirth must not be null");
        Objects.requireNonNull(gender, "gender must not be null");
        Objects.requireNonNull(residenceType, "residenceType must not be null");

        String resolvedRelationship = normalizeOptional(relationshipToHead);
        if (resolvedRelationship == null) {
            resolvedRelationship = DEFAULT_HEAD_RELATIONSHIP;
        }

        Resident resident = new Resident();
        resident.setHousehold(household);
        resident.setFullName(fullName.trim());
        resident.setDateOfBirth(dateOfBirth);
        resident.setGender(gender);
        resident.setIdentityNumber(normalizeOptional(identityNumber));
        resident.setPhone(normalizeOptional(phone));
        resident.setRelationshipToHead(resolvedRelationship);
        resident.setResidenceType(residenceType);
        resident.setStatus(ResidentStatus.ACTIVE);
        resident.setDeleted(false);
        return residentRepository.saveAndFlush(resident);
    }

    @Transactional(readOnly = true)
    public List<Resident> findAllNonDeletedByHouseholdId(Long householdId) {
        if (householdId == null) {
            return List.of();
        }
        return residentRepository.findAllByHouseholdIdAndDeletedFalseOrderByIdAsc(householdId);
    }

    @Transactional
    public List<Resident> lockByIdsOrderByIdAsc(Collection<Long> residentIds) {
        if (residentIds == null || residentIds.isEmpty()) {
            return List.of();
        }
        List<Long> sortedUniqueIds = residentIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        if (sortedUniqueIds.isEmpty()) {
            return List.of();
        }
        return residentRepository.findAllByIdInForUpdateOrderByIdAsc(sortedUniqueIds);
    }

    @Transactional
    public ResidencyChange recordResidencyChange(
            Resident resident,
            Household fromHousehold,
            Household toHousehold,
            Long actorUserId,
            ResidencyChangeType type,
            LocalDate effectiveDate,
            String reason) {
        Objects.requireNonNull(resident, "resident must not be null");
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(effectiveDate, "effectiveDate must not be null");

        ResidencyChange change = new ResidencyChange();
        change.setResident(resident);
        change.setFromHousehold(fromHousehold);
        change.setToHousehold(toHousehold);
        change.setRecordedBy(entityManager.getReference(User.class, actorUserId));
        change.setType(type);
        change.setEffectiveDate(effectiveDate);
        change.setReason(normalizeOptional(reason));
        return residencyChangeRepository.saveAndFlush(change);
    }

    private static String normalizeOptional(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }
}

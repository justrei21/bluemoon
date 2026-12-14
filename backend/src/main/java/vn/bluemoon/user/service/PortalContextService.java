package vn.bluemoon.user.service;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.entity.HouseholdStatus;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Single anti-IDOR resolver for the Phase 2 resident portal (SPEC 2.2).
 *
 * <p>A portal call is allowed only while the link is still valid: the account is {@code ACTIVE},
 * its resident is active and not deleted, the resident's household is active and not deleted,
 * and the household's apartment is not deleted. Any other state is rejected with
 * {@link AccessDeniedException} ({@code 403}) so a moved-out resident never sees old data.
 */
@Service
public class PortalContextService {

    private static final String DENIED_MESSAGE = "Account is not linked to an active household";

    private final UserRepository userRepository;

    public PortalContextService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PortalContext resolve(Long userId) {
        if (userId == null) {
            throw denied();
        }
        User user = userRepository.findWithResidentGraphById(userId).orElseThrow(PortalContextService::denied);
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw denied();
        }

        Resident resident = user.getResident();
        if (resident == null || resident.isDeleted() || resident.getStatus() != ResidentStatus.ACTIVE) {
            throw denied();
        }

        Household household = resident.getHousehold();
        if (household == null || household.isDeleted() || household.getStatus() != HouseholdStatus.ACTIVE) {
            throw denied();
        }

        Apartment apartment = household.getApartment();
        if (apartment == null || apartment.isDeleted()) {
            throw denied();
        }

        return new PortalContext(user.getId(), resident.getId(), household.getId(), apartment.getId());
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException(DENIED_MESSAGE);
    }
}

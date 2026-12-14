package vn.bluemoon.household.service;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.household.dto.PortalApartmentResponse;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.service.PortalContextService;

/**
 * Read-only resident portal service returning the caller's linked apartment and household details.
 */
@Service
public class PortalHouseholdService {

    private final PortalContextService portalContextService;
    private final HouseholdRepository householdRepository;

    public PortalHouseholdService(
            PortalContextService portalContextService,
            HouseholdRepository householdRepository) {
        this.portalContextService = portalContextService;
        this.householdRepository = householdRepository;
    }

    @Transactional(readOnly = true)
    public PortalApartmentResponse getMyApartment(Long userId) {
        PortalContext context = portalContextService.resolve(userId);
        Household household = householdRepository
                .findWithApartmentFloorAndHeadByIdAndDeletedFalse(context.householdId())
                .orElseThrow(() -> new AccessDeniedException("Linked household is no longer available"));
        Apartment apartment = household.getApartment();
        String headName = household.getHeadResident() != null
                ? household.getHeadResident().getFullName()
                : null;
        return new PortalApartmentResponse(
                apartment.getId(),
                apartment.getCode(),
                apartment.getFloor().getNumber(),
                apartment.getType(),
                apartment.getArea(),
                apartment.getStatus(),
                household.getId(),
                household.getCode(),
                household.getStartDate(),
                headName);
    }
}

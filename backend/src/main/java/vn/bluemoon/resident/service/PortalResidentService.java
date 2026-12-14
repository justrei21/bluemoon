package vn.bluemoon.resident.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.resident.dto.PortalTemporaryStaysResponse;
import vn.bluemoon.resident.dto.ResidentResponse;
import vn.bluemoon.resident.dto.TemporaryAbsenceResponse;
import vn.bluemoon.resident.dto.TemporaryResidenceResponse;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.repository.TemporaryAbsenceRepository;
import vn.bluemoon.resident.repository.TemporaryResidenceRepository;
import vn.bluemoon.user.dto.PortalContext;
import vn.bluemoon.user.service.PortalContextService;

/**
 * Read-only resident portal service for household members and temporary residence/absence records.
 */
@Service
public class PortalResidentService {

    private final PortalContextService portalContextService;
    private final ResidentRepository residentRepository;
    private final TemporaryResidenceRepository temporaryResidenceRepository;
    private final TemporaryAbsenceRepository temporaryAbsenceRepository;

    public PortalResidentService(
            PortalContextService portalContextService,
            ResidentRepository residentRepository,
            TemporaryResidenceRepository temporaryResidenceRepository,
            TemporaryAbsenceRepository temporaryAbsenceRepository) {
        this.portalContextService = portalContextService;
        this.residentRepository = residentRepository;
        this.temporaryResidenceRepository = temporaryResidenceRepository;
        this.temporaryAbsenceRepository = temporaryAbsenceRepository;
    }

    @Transactional(readOnly = true)
    public List<ResidentResponse> listMyResidents(Long userId) {
        PortalContext context = portalContextService.resolve(userId);
        return residentRepository
                .findAllWithHouseholdAndApartmentByHouseholdIdAndDeletedFalseOrderByIdAsc(context.householdId())
                .stream()
                .map(ResidentMapper::toResidentResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PortalTemporaryStaysResponse listMyTemporaryStays(Long userId) {
        PortalContext context = portalContextService.resolve(userId);
        List<TemporaryResidenceResponse> residences = temporaryResidenceRepository
                .findAllWithDetailsByHouseholdIdOrderByFromDateDescIdDesc(context.householdId())
                .stream()
                .map(TemporaryStayMapper::toResidenceResponse)
                .toList();
        List<TemporaryAbsenceResponse> absences = temporaryAbsenceRepository
                .findAllWithDetailsByHouseholdIdOrderByFromDateDescIdDesc(context.householdId())
                .stream()
                .map(TemporaryStayMapper::toAbsenceResponse)
                .toList();
        return new PortalTemporaryStaysResponse(residences, absences);
    }
}

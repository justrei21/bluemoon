package vn.bluemoon.complaint.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import vn.bluemoon.complaint.dto.ComplaintResponse;
import vn.bluemoon.complaint.entity.Complaint;
import vn.bluemoon.household.dto.HouseholdSummary;
import vn.bluemoon.household.service.HouseholdQueryService;

/**
 * Maps complaints to DTOs; apartment codes are read through the household read-only query service.
 */
@Component
public class ComplaintMapper {

    private final HouseholdQueryService householdQueryService;

    public ComplaintMapper(HouseholdQueryService householdQueryService) {
        this.householdQueryService = householdQueryService;
    }

    public ComplaintResponse toResponse(Complaint complaint) {
        return toResponse(complaint, apartmentCodes(List.of(complaint)));
    }

    public List<ComplaintResponse> toResponses(Collection<Complaint> complaints) {
        Map<Long, String> codes = apartmentCodes(complaints);
        return complaints.stream().map(c -> toResponse(c, codes)).toList();
    }

    private Map<Long, String> apartmentCodes(Collection<Complaint> complaints) {
        Map<Long, String> codes = new HashMap<>();
        for (Complaint complaint : complaints) {
            codes.computeIfAbsent(complaint.getHouseholdId(), id -> householdQueryService.findById(id)
                    .map(HouseholdSummary::apartmentCode)
                    .orElse(null));
        }
        return codes;
    }

    private static ComplaintResponse toResponse(Complaint c, Map<Long, String> codes) {
        return new ComplaintResponse(
                c.getId(),
                c.getHouseholdId(),
                codes.get(c.getHouseholdId()),
                c.getCreatedByUserId(),
                c.getTitle(),
                c.getContent(),
                c.getCategory(),
                c.getStatus(),
                c.getAdminResponse(),
                c.getHandledByUserId(),
                c.getHandledAt(),
                c.getCreatedAt(),
                c.getUpdatedAt());
    }
}

package vn.bluemoon.statistics.controller;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.statistics.dto.BillingStatisticsResponse;
import vn.bluemoon.statistics.dto.ContributionStatisticsResponse;
import vn.bluemoon.statistics.service.StatisticsService;

@RestController
@RequestMapping("/api/statistics")
@PreAuthorize("hasRole('ADMIN')")
public class StatisticsController {

    private final StatisticsService service;

    public StatisticsController(StatisticsService service) {
        this.service = service;
    }

    @GetMapping("/billing")
    public ResponseEntity<ApiResponse<BillingStatisticsResponse>> billing(
            @RequestParam Short year,
            @RequestParam Byte month) {
        return ResponseEntity.ok(ApiResponse.ok(service.billingStats(year, month)));
    }

    @GetMapping("/contributions")
    public ResponseEntity<ApiResponse<List<ContributionStatisticsResponse>>> contributions() {
        return ResponseEntity.ok(ApiResponse.ok(service.contributionStats()));
    }

    @GetMapping("/contributions/{id}")
    public ResponseEntity<ApiResponse<ContributionStatisticsResponse>> contributionById(
            @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(service.contributionStatById(id)));
    }
}

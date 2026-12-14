package vn.bluemoon.report.controller;

import java.time.LocalDate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.report.dto.ReportFormat;
import vn.bluemoon.report.service.ReportService;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.security.AuthPrincipal;

@RestController
@RequestMapping("/api/admin/reports")
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/residents")
    public ResponseEntity<byte[]> residents(
            @RequestParam String format,
            @RequestParam(required = false) Long householdId,
            @RequestParam(required = false) ResidentStatus status,
            @AuthenticationPrincipal AuthPrincipal principal) {
        ReportFormat reportFormat = ReportFormat.parse(format);
        byte[] bytes = service.residents(reportFormat, householdId, status, principal.userId());
        return download(bytes, reportFormat, "Danh_sach_cu_dan");
    }

    @GetMapping("/temporary-stays")
    public ResponseEntity<byte[]> temporaryStays(
            @RequestParam String format,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @AuthenticationPrincipal AuthPrincipal principal) {
        ReportFormat reportFormat = ReportFormat.parse(format);
        byte[] bytes = service.temporaryStays(
                reportFormat, fromDate, toDate, principal.userId());
        return download(bytes, reportFormat, "Danh_sach_tam_tru_tam_vang");
    }

    @GetMapping("/invoices/{id}/receipt")
    public ResponseEntity<byte[]> invoiceReceipt(
            @PathVariable Long id,
            @RequestParam String format,
            @AuthenticationPrincipal AuthPrincipal principal) {
        ReportFormat reportFormat = ReportFormat.parse(format);
        byte[] bytes = service.invoiceReceipt(reportFormat, id, principal.userId());
        return download(bytes, reportFormat, "Bien_nhan_hoa_don_" + id);
    }

    @GetMapping("/contributions/{id}/ledger")
    public ResponseEntity<byte[]> contributionLedger(
            @PathVariable Long id,
            @RequestParam String format,
            @AuthenticationPrincipal AuthPrincipal principal) {
        ReportFormat reportFormat = ReportFormat.parse(format);
        byte[] bytes = service.contributionLedger(reportFormat, id, principal.userId());
        return download(bytes, reportFormat, "So_thu_quy_" + id);
    }

    private static ResponseEntity<byte[]> download(
            byte[] bytes, ReportFormat format, String fileName) {
        String extension = format.name();
        MediaType mediaType = format == ReportFormat.pdf
                ? MediaType.APPLICATION_PDF
                : MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        String contentDisposition = "attachment; filename=\"" + fileName + "." + extension + "\"";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition)
                .contentType(mediaType)
                .contentLength(bytes.length)
                .body(bytes);
    }
}

package vn.bluemoon.report.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.billing.entity.Invoice;
import vn.bluemoon.billing.entity.InvoiceItem;
import vn.bluemoon.billing.repository.InvoiceItemRepository;
import vn.bluemoon.billing.repository.InvoiceRepository;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.contribution.entity.ResidentContribution;
import vn.bluemoon.contribution.entity.ResidentContributionStatus;
import vn.bluemoon.contribution.repository.ContributionRepository;
import vn.bluemoon.contribution.repository.ResidentContributionRepository;
import vn.bluemoon.report.dto.ReportFormat;
import vn.bluemoon.report.exporter.ExcelExporter;
import vn.bluemoon.report.exporter.PdfExporter;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.entity.TemporaryAbsence;
import vn.bluemoon.resident.entity.TemporaryResidence;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.resident.repository.TemporaryAbsenceRepository;
import vn.bluemoon.resident.repository.TemporaryResidenceRepository;

@Service
public class ReportService {

    private final ResidentRepository residentRepository;
    private final TemporaryResidenceRepository temporaryResidenceRepository;
    private final TemporaryAbsenceRepository temporaryAbsenceRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final ResidentContributionRepository residentContributionRepository;
    private final ContributionRepository contributionRepository;
    private final AuditLogService auditLogService;

    public ReportService(
            ResidentRepository residentRepository,
            TemporaryResidenceRepository temporaryResidenceRepository,
            TemporaryAbsenceRepository temporaryAbsenceRepository,
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            ResidentContributionRepository residentContributionRepository,
            ContributionRepository contributionRepository,
            AuditLogService auditLogService) {
        this.residentRepository = residentRepository;
        this.temporaryResidenceRepository = temporaryResidenceRepository;
        this.temporaryAbsenceRepository = temporaryAbsenceRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.residentContributionRepository = residentContributionRepository;
        this.contributionRepository = contributionRepository;
        this.auditLogService = auditLogService;
    }

    // Not readOnly: every export writes an EXPORT_REPORT AuditLog row in the same transaction.
    @Transactional
    public byte[] residents(ReportFormat format, Long householdId,
                             ResidentStatus status, Long actorId) {
        List<Resident> residents = residentRepository.searchResidents(
                        null, null, householdId, null, null, status,
                        PageRequest.of(0, 100)).getContent();
        List<String> headers = List.of("Mã", "Họ tên", "Căn hộ", "Hộ", "Số CMND/CCCD",
                "Quan hệ", "Loại cư trú", "Trạng thái");
        List<List<String>> rows = residents.stream().map(r -> List.of(
                String.valueOf(r.getId()), r.getFullName(),
                r.getHousehold().getApartment().getCode(), r.getHousehold().getCode(),
                safe(r.getIdentityNumber()), r.getRelationshipToHead(),
                r.getResidenceType().name(), r.getStatus().name())).toList();
        auditLogService.log(actorId, "EXPORT_REPORT", "ResidentReport", null,
                auditDetail("format", format.name(), "householdId", householdId));
        return export(format, "DANH SACH CU DAN", "Danh_sach_cu_dan",
                headers, rows);
    }

    // Not readOnly: every export writes an EXPORT_REPORT AuditLog row in the same transaction.
    @Transactional
    public byte[] temporaryStays(ReportFormat format, LocalDate fromDate,
                                  LocalDate toDate, Long actorId) {
        PageRequest page = PageRequest.of(0, 100);
        List<TemporaryResidence> residences = temporaryResidenceRepository
                .searchTemporaryResidences(null, null, null, null,
                        fromDate, toDate, null, page).getContent();
        List<TemporaryAbsence> absences = temporaryAbsenceRepository
                .searchTemporaryAbsences(null, null, null, null,
                        fromDate, toDate, null, page).getContent();
        List<String> headers = List.of("Loại", "Mã", "Nhân khẩu", "Căn hộ/Hộ",
                "Từ ngày", "Đến ngày", "Nội dung", "Trạng thái");
        List<List<String>> rows = new ArrayList<>();
        for (TemporaryResidence record : residences) {
            rows.add(List.of("Tạm trú", String.valueOf(record.getId()),
                    record.getResident().getFullName(),
                    record.getHousehold().getCode(),
                    String.valueOf(record.getFromDate()), String.valueOf(record.getToDate()),
                    record.getPermanentAddress(), record.getStatus().name()));
        }
        for (TemporaryAbsence record : absences) {
            rows.add(List.of("Tạm vắng", String.valueOf(record.getId()),
                    record.getResident().getFullName(),
                    record.getResident().getHousehold().getCode(),
                    String.valueOf(record.getFromDate()), String.valueOf(record.getToDate()),
                    record.getDestination(), record.getStatus().name()));
        }
        auditLogService.log(actorId, "EXPORT_REPORT", "TemporaryStayReport", null,
                auditDetail("format", format.name(), "fromDate", fromDate, "toDate", toDate));
        return export(format, "DANH SACH TAM TRU TAM VANG", "Danh_sach_tam_tru_tam_vang",
                headers, rows);
    }

    // Not readOnly: every export writes an EXPORT_REPORT AuditLog row in the same transaction.
    @Transactional
    public byte[] invoiceReceipt(ReportFormat format, Long invoiceId, Long actorId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found: " + invoiceId));
        List<InvoiceItem> items = invoiceItemRepository
                .findAllByInvoiceIdOrderByIdAsc(invoiceId);
        List<String> headers = List.of("Khoản thu", "Loại phí", "Số tiền",
                "Đơn giá", "Diện tích", "Xe");
        List<List<String>> rows = items.stream().filter(InvoiceItem::isActive)
                .map(item -> List.of(
                        String.valueOf(item.getBill().getId()),
                        item.getFeeTypeCode().name(),
                        amount(item.getAmount()), amount(item.getUnitPrice()),
                        amount(item.getArea()), safe(item.getVehicleCount())))
                .toList();
        auditLogService.log(actorId, "EXPORT_REPORT", "Invoice", invoiceId,
                Map.of("format", format.name(), "invoiceNumber", invoice.getNumber()));
        return export(format, "BIEN NHAN HOA DON " + invoice.getNumber(),
                "Bien_nhan_" + invoice.getNumber(), headers, rows);
    }

    // Not readOnly: every export writes an EXPORT_REPORT AuditLog row in the same transaction.
    @Transactional
    public byte[] contributionLedger(ReportFormat format, Long contributionId, Long actorId) {
        contributionRepository.findById(contributionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Contribution not found: " + contributionId));
        List<ResidentContribution> records = residentContributionRepository
                .findAllByContributionIdOrderByIdDesc(contributionId);
        List<String> headers = List.of("Mã", "Hộ", "Người nộp", "Số tiền",
                "Trạng thái", "Mã tham chiếu");
        List<List<String>> rows = records.stream()
                .filter(record -> record.getStatus() == ResidentContributionStatus.PAID)
                .map(record -> List.of(
                        String.valueOf(record.getId()),
                        record.getHousehold().getCode(),
                        record.getPayerName(), amount(record.getAmount()),
                        record.getStatus().name(), safe(record.getPaymentReferenceCode())))
                .toList();
        auditLogService.log(actorId, "EXPORT_REPORT", "ContributionLedger",
                contributionId, Map.of("format", format.name()));
        return export(format, "SO THU QUY TU NGUYEN",
                "So_thu_quy_" + contributionId, headers, rows);
    }

    private byte[] export(ReportFormat format, String title, String fileName,
                          List<String> headers, List<List<String>> rows) {
        return format == ReportFormat.pdf
                ? PdfExporter.table(title, headers, rows)
                : ExcelExporter.table(headers, rows);
    }

    /** Map.of rejects null values; optional filters are simply omitted from the audit detail. */
    private static Map<String, Object> auditDetail(Object... keyValues) {
        Map<String, Object> detail = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            if (keyValues[i + 1] != null) {
                detail.put((String) keyValues[i], keyValues[i + 1]);
            }
        }
        return detail;
    }

    private static String amount(java.math.BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private static String safe(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}

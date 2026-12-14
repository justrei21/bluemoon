package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.bluemoon.billing.dto.BillResponse;
import vn.bluemoon.billing.dto.InvoiceCreateRequest;
import vn.bluemoon.billing.dto.InvoiceResponse;
import vn.bluemoon.billing.service.InvoiceService;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Phase 2 report exports (Excel/PDF). Regression for exports failing with 500 because the service ran in a
 * read-only transaction while writing the EXPORT_REPORT AuditLog, and because Map.of rejected null filters.
 */
@AutoConfigureMockMvc
class ReportExportIT extends AbstractBillingIntegrationTest {

    private static final String PREFIX = "TST-rpt-";
    private static final byte[] PDF_MAGIC = "%PDF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] XLSX_MAGIC = {'P', 'K'};

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private InvoiceService invoiceService;

    private User admin;
    private String adminToken;
    private String userToken;
    private Long invoiceId;

    @BeforeEach
    void setUp() {
        cleanupUsers();
        admin = createUser("admin", UserRole.ADMIN);
        adminToken = jwtService.generateToken(admin.getId(), UserRole.ADMIN, 0);
        User user = createUser("user", UserRole.USER);
        userToken = jwtService.generateToken(user.getId(), UserRole.USER, 0);
    }

    @AfterEach
    void tearDown() {
        if (invoiceId != null) {
            jdbcTemplate.update("DELETE FROM payment_references WHERE invoice_id = ?", invoiceId);
            jdbcTemplate.update("DELETE FROM invoice_items WHERE invoice_id = ?", invoiceId);
            jdbcTemplate.update("DELETE FROM invoices WHERE id = ?", invoiceId);
            invoiceId = null;
        }
        cleanupUsers();
    }

    @Test
    void residentsAndTemporaryStays_exportExcelAndPdf_withAndWithoutOptionalFilters() throws Exception {
        byte[] xlsx = download("/api/admin/reports/residents?format=xlsx");
        assertThat(Arrays.copyOf(xlsx, 2)).isEqualTo(XLSX_MAGIC);

        byte[] pdf = download("/api/admin/reports/residents?format=pdf");
        assertThat(Arrays.copyOf(pdf, 4)).isEqualTo(PDF_MAGIC);

        byte[] stays = download("/api/admin/reports/temporary-stays?format=pdf&fromDate=2026-01-01&toDate=2026-12-31");
        assertThat(Arrays.copyOf(stays, 4)).isEqualTo(PDF_MAGIC);

        assertThat(exportAuditCount()).isEqualTo(3);
    }

    @Test
    void invoiceReceipt_exportsPdfForRealInvoice_andWritesAuditLog() throws Exception {
        BillingFixture fixture = createFixture(unusedPeriod(), "65.00");
        billingGenerationService.generate(fixture.period().getYear(), fixture.period().getMonthValue(),
                fixture.period().atDay(15), null);
        List<Long> billIds = Arrays.stream(billsFor(fixture)).map(BillResponse::id).toList();
        assertThat(billIds).isNotEmpty();
        InvoiceResponse invoice = invoiceService.createInvoice(
                new InvoiceCreateRequest(fixture.householdId(), billIds), admin.getId());
        invoiceId = invoice.id();

        byte[] pdf = download("/api/admin/reports/invoices/" + invoiceId + "/receipt?format=pdf");
        assertThat(Arrays.copyOf(pdf, 4)).isEqualTo(PDF_MAGIC);

        byte[] xlsx = download("/api/admin/reports/invoices/" + invoiceId + "/receipt?format=xlsx");
        assertThat(Arrays.copyOf(xlsx, 2)).isEqualTo(XLSX_MAGIC);

        Integer receiptAudits = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'EXPORT_REPORT' AND entity_type = 'Invoice' "
                        + "AND entity_id = ? AND actor_user_id = ?", Integer.class, invoiceId, admin.getId());
        assertThat(receiptAudits).isEqualTo(2);
    }

    @Test
    void exports_enforceAdminOnly_andReturn404ForMissingInvoice() throws Exception {
        String receipt = "/api/admin/reports/invoices/999999999/receipt?format=pdf";
        mockMvc.perform(get(receipt)).andExpect(status().isUnauthorized());
        mockMvc.perform(bearer(get(receipt), userToken)).andExpect(status().isForbidden());
        mockMvc.perform(bearer(get(receipt), adminToken)).andExpect(status().isNotFound());
        mockMvc.perform(bearer(get("/api/admin/reports/residents?format=docx"), adminToken))
                .andExpect(status().isBadRequest());
        assertThat(exportAuditCount()).isZero();
    }

    private byte[] download(String url) throws Exception {
        return mockMvc.perform(bearer(get(url), adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
    }

    private static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder builder, String token) {
        return builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private int exportAuditCount() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'EXPORT_REPORT' AND actor_user_id = ?",
                Integer.class, admin.getId());
        return count == null ? 0 : count;
    }

    private User createUser(String name, UserRole role) {
        User user = new User();
        user.setUsername(PREFIX + name);
        user.setPasswordHash(passwordEncoder.encode("ReportPass123!"));
        user.setFullName("Report Export " + name);
        user.setEmail(PREFIX.toLowerCase() + name + "@example.com");
        user.setPhone("0912345678");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    private void cleanupUsers() {
        jdbcTemplate.update("DELETE a FROM audit_logs a JOIN users u ON u.id = a.actor_user_id WHERE u.username LIKE ?",
                PREFIX + "%");
        jdbcTemplate.update("DELETE FROM users WHERE username LIKE ?", PREFIX + "%");
    }
}

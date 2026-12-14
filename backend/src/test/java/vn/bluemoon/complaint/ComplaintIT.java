package vn.bluemoon.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.bluemoon.apartment.repository.ApartmentRepository;
import vn.bluemoon.apartment.repository.FloorRepository;
import vn.bluemoon.household.repository.HouseholdRepository;
import vn.bluemoon.resident.repository.ResidentRepository;
import vn.bluemoon.security.JwtService;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.repository.UserRepository;

/**
 * P3-01: resident complaints — ownership from PortalContext, anti-IDOR, admin handling with AuditLog.
 */
@AutoConfigureMockMvc
class ComplaintIT extends AbstractIntegrationTest {

    private static final String NEW_COMPLAINT = """
            {"title":"Thang máy kêu to","content":"Thang máy block A kêu to từ tối qua","category":"FACILITY"}
            """;

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private FloorRepository floorRepository;
    @Autowired private ApartmentRepository apartmentRepository;
    @Autowired private HouseholdRepository householdRepository;
    @Autowired private ResidentRepository residentRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private ComplaintTestFixture fx;

    private User admin;

    @BeforeEach
    void setUp() {
        fx = new ComplaintTestFixture(jdbc, floorRepository, apartmentRepository, householdRepository,
                residentRepository, userRepository, passwordEncoder, jwtService);
        fx.cleanup();
        admin = fx.createUser("admin", UserRole.ADMIN, null);
    }

    @AfterEach
    void tearDown() {
        fx.cleanup();
    }

    @Test
    void user_createsComplaintForOwnHousehold_andSeesItInListAndDetail() throws Exception {
        User userA = fx.createLinkedUser("A");
        long householdA = fx.householdIdOf(userA);

        long id = createComplaint(userA);

        perform(get("/api/portal/complaints/" + id), userA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.householdId").value(householdA))
                .andExpect(jsonPath("$.data.createdByUserId").value(userA.getId()))
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andExpect(jsonPath("$.data.category").value("FACILITY"))
                .andExpect(jsonPath("$.data.apartmentCode").isNotEmpty())
                .andExpect(jsonPath("$.data.adminResponse").doesNotExist());

        perform(get("/api/portal/complaints?status=OPEN"), userA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id", hasItem((int) id)));
    }

    @Test
    void createRejectsClientSuppliedHouseholdOrStatus_andInvalidBody() throws Exception {
        User userA = fx.createLinkedUser("A");
        User userB = fx.createLinkedUser("B");
        String spoofed = """
                {"title":"x","content":"y","category":"OTHER","householdId":%d}
                """.formatted(fx.householdIdOf(userB));

        perform(post("/api/portal/complaints").contentType(MediaType.APPLICATION_JSON).content(spoofed), userA)
                .andExpect(status().isBadRequest());
        perform(post("/api/portal/complaints").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"content\":\"y\",\"category\":\"OTHER\",\"status\":\"RESOLVED\"}"), userA)
                .andExpect(status().isBadRequest());
        perform(post("/api/portal/complaints").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"  \",\"content\":\"y\",\"category\":\"OTHER\"}"), userA)
                .andExpect(status().isBadRequest());
        perform(post("/api/portal/complaints").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"content\":\"y\",\"category\":\"UNKNOWN\"}"), userA)
                .andExpect(status().isBadRequest());

        assertThat(fx.countComplaintsBy(userA)).isZero();
    }

    @Test
    void antiIdor_otherHousehold404_unlinked403_adminOnPortal403_userOnAdmin403() throws Exception {
        User userA = fx.createLinkedUser("A");
        User userB = fx.createLinkedUser("B");
        User unlinked = fx.createUser("unlinked", UserRole.USER, null);
        long idA = createComplaint(userA);

        perform(get("/api/portal/complaints/" + idA), userB).andExpect(status().isNotFound());
        perform(get("/api/portal/complaints"), userB)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id", not(hasItem((int) idA))));

        perform(get("/api/portal/complaints"), unlinked).andExpect(status().isForbidden());
        perform(post("/api/portal/complaints").contentType(MediaType.APPLICATION_JSON).content(NEW_COMPLAINT),
                unlinked).andExpect(status().isForbidden());

        perform(get("/api/portal/complaints"), admin).andExpect(status().isForbidden());
        perform(post("/api/portal/complaints").contentType(MediaType.APPLICATION_JSON).content(NEW_COMPLAINT),
                admin).andExpect(status().isForbidden());

        perform(get("/api/admin/complaints"), userA).andExpect(status().isForbidden());
        perform(get("/api/admin/complaints/" + idA), userA).andExpect(status().isForbidden());
        perform(patch("/api/admin/complaints/" + idA).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"RESOLVED\",\"adminResponse\":\"ok\"}"), userA)
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/portal/complaints")).andExpect(status().isUnauthorized());
    }

    @Test
    void admin_listsFiltersAndResolvesComplaint_withAuditLog_andResidentSeesResponse() throws Exception {
        User userA = fx.createLinkedUser("A");
        long id = createComplaint(userA);

        perform(get("/api/admin/complaints").param("status", "OPEN").param("keyword", "THANG MÁY"), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id", hasItem((int) id)));
        perform(get("/api/admin/complaints?status=RESOLVED"), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id", not(hasItem((int) id))));

        patchStatus(id, "{\"status\":\"RESOLVED\"}").andExpect(status().isBadRequest());
        patchStatus(id, "{\"status\":\"OPEN\",\"adminResponse\":\"x\"}").andExpect(status().isBadRequest());
        patchStatus(id, "{\"status\":\"IN_PROGRESS\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));
        patchStatus(id, "{\"status\":\"RESOLVED\",\"adminResponse\":\"Đã thay cáp thang máy\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"))
                .andExpect(jsonPath("$.data.handledByUserId").value(admin.getId()))
                .andExpect(jsonPath("$.data.handledAt").isNotEmpty());

        Integer audits = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'COMPLAINT_UPDATE' AND entity_id = ? AND actor_user_id = ?",
                Integer.class, id, admin.getId());
        assertThat(audits).isEqualTo(2);

        perform(get("/api/portal/complaints/" + id), userA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"))
                .andExpect(jsonPath("$.data.adminResponse").value("Đã thay cáp thang máy"));

        patchStatus(id, "{\"status\":\"CLOSED\"}").andExpect(status().isOk());
        patchStatus(id, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isConflict());
        patchStatus(999_999_999L, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isNotFound());
        perform(get("/api/admin/complaints/" + id), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CLOSED"));
    }

    @Test
    void schemaRejectsInvalidStatusCategoryAndHalfHandledRows() {
        User userA = fx.createLinkedUser("A");
        long household = fx.householdIdOf(userA);
        String sql = "INSERT INTO complaints (household_id, created_by_user_id, title, content, category, status,"
                + " handled_by, handled_at) VALUES (?, ?, 't', 'c', ?, ?, ?, ?)";

        assertThatThrownBy(() -> jdbc.update(sql, household, userA.getId(), "OTHER", "DONE", null, null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_complaints_status");
        assertThatThrownBy(() -> jdbc.update(sql, household, userA.getId(), "PARKING", "OPEN", null, null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_complaints_category");
        assertThatThrownBy(() -> jdbc.update(sql, household, userA.getId(), "OTHER", "OPEN", admin.getId(), null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_complaints_handled_pair");
    }

    private long createComplaint(User user) throws Exception {
        String body = perform(post("/api/portal/complaints")
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_COMPLAINT), user)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("OPEN"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).at("/data/id").asLong();
    }

    private ResultActions patchStatus(long id, String body) throws Exception {
        return perform(patch("/api/admin/complaints/" + id)
                .contentType(MediaType.APPLICATION_JSON).content(body), admin);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, User caller) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + fx.token(caller)));
    }
}

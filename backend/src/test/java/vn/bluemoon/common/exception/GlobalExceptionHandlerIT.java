package vn.bluemoon.common.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.bluemoon.apartment.entity.FloorType;
import vn.bluemoon.support.AbstractIntegrationTest;

@AutoConfigureMockMvc(addFilters = false)
class GlobalExceptionHandlerIT extends AbstractIntegrationTest {

    private static final String BASE = "/api/test/exceptions";
    private static final String TEST_PREFIX = "TST-";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestExceptionPersistenceHelper persistenceHelper;

    private Long createdFloorId;

    @BeforeEach
    void setUp() {
        persistenceHelper.cleanupTestData(TEST_PREFIX, null);
        this.createdFloorId = persistenceHelper.ensureFloorExists(1, FloorType.KIOT).orElse(null);
    }

    @AfterEach
    void tearDown() {
        persistenceHelper.cleanupTestData(TEST_PREFIX, createdFloorId);
        this.createdFloorId = null;
    }

    @Test
    void validationAndBadRequestCases_returnExpected400CodesAndFields() throws Exception {
        mockMvc.perform(post(BASE + "/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"\",\"count\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.code").isNotEmpty())
                .andExpect(jsonPath("$.error.fields.count").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        mockMvc.perform(get(BASE + "/param-validation").param("min", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields.min").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        MvcResult unknownFieldResult = assertErrorResponse(
                post(BASE + "/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TST-OK\",\"count\":1,\"unknownField\":\"abc\"}"),
                HttpStatus.BAD_REQUEST,
                "BAD_REQUEST");
        assertThat(unknownFieldResult.getResponse().getContentAsString())
                .doesNotContain("UnrecognizedPropertyException")
                .doesNotContain("TestExceptionFixtureController");

        assertErrorResponse(
                post(BASE + "/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"),
                HttpStatus.BAD_REQUEST,
                "BAD_REQUEST");

        assertErrorResponse(get(BASE + "/items/not-a-number"), HttpStatus.BAD_REQUEST, "BAD_REQUEST");
        assertErrorResponse(get(BASE + "/required-param"), HttpStatus.BAD_REQUEST, "BAD_REQUEST");
        assertErrorResponse(get(BASE + "/business-rule"), HttpStatus.BAD_REQUEST, "BUSINESS_RULE");
    }

    @Test
    void authAccessNotFoundAndFrameworkStatusCases_preserveStatusAndFormat() throws Exception {
        MvcResult authResult = assertErrorResponse(
                get(BASE + "/auth-error"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
        assertThat(authResult.getResponse().getContentAsString())
                .doesNotContain("secret-admin");

        assertErrorResponse(get(BASE + "/access-denied"), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertErrorResponse(get(BASE + "/not-found"), HttpStatus.NOT_FOUND, "NOT_FOUND");
        assertErrorResponse(get(BASE + "/route-does-not-exist"), HttpStatus.NOT_FOUND, "NOT_FOUND");

        assertErrorResponse(delete(BASE + "/valid"), HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED");
        assertErrorResponse(
                post(BASE + "/valid")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text"),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void conflictLockRateLimitAndUnexpectedErrors_returnExpectedCodes() throws Exception {
        assertErrorResponse(get(BASE + "/conflict"), HttpStatus.CONFLICT, "CONFLICT");
        assertErrorResponse(get(BASE + "/lock-failure"), HttpStatus.CONFLICT, "CONFLICT");
        assertErrorResponse(get(BASE + "/rate-limit"), HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED");

        MvcResult unexpected = assertErrorResponse(
                get(BASE + "/unexpected"), HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR");
        assertThat(unexpected.getResponse().getContentAsString())
                .doesNotContain("IllegalStateException")
                .doesNotContain("secret-token-value");
    }

    @Test
    void mysqlUniqueViolation_returns409Conflict() throws Exception {
        mockMvc.perform(post(BASE + "/mysql-apartment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TST-DUP-01\",\"area\":50.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertErrorResponse(
                post(BASE + "/mysql-apartment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TST-DUP-01\",\"area\":65.00}"),
                HttpStatus.CONFLICT,
                "CONFLICT");
    }

    @Test
    void mysqlCheckViolation_returns500InternalErrorWithoutLeakingDetails() throws Exception {
        MvcResult result = assertErrorResponse(
                post(BASE + "/mysql-apartment")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"TST-CHK-01\",\"area\":0.00}"),
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR");

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("3819")
                .doesNotContain("apartments_chk")
                .doesNotContain("DataIntegrityViolationException");
    }

    private MvcResult assertErrorResponse(
            MockHttpServletRequestBuilder request, HttpStatus expectedStatus, String expectedCode)
            throws Exception {
        return mockMvc.perform(request)
                .andExpect(status().is(expectedStatus.value()))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value(expectedCode))
                .andExpect(jsonPath("$.error.message").isNotEmpty())
                .andExpect(jsonPath("$.error.fields").isEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andReturn();
    }
}

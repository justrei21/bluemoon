package vn.bluemoon.common.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.common.dto.ApiResponse;

/**
 * Test-only controller for exercising {@link GlobalExceptionHandler} through MockMvc.
 */
@Validated
@RestController
@RequestMapping("/api/test/exceptions")
class TestExceptionFixtureController {

    private final TestExceptionPersistenceHelper persistenceHelper;

    TestExceptionFixtureController(TestExceptionPersistenceHelper persistenceHelper) {
        this.persistenceHelper = persistenceHelper;
    }

    record ValidatedPayload(
            @NotBlank(message = "Code must not be blank")
            @Size(min = 3, message = "Code length must be >= 3")
            String code,
            @NotNull(message = "Count is required")
            @Min(value = 1, message = "Count must be >= 1")
            Integer count) {
    }

    record ApartmentCreatePayload(@NotBlank String code, @NotNull BigDecimal area) {
    }

    @PostMapping("/valid")
    public ApiResponse<String> valid(@Valid @RequestBody ValidatedPayload payload) {
        return ApiResponse.ok(payload.code());
    }

    @GetMapping("/param-validation")
    public ApiResponse<Integer> paramValidation(
            @RequestParam
            @Min(value = 1, message = "min must be >= 1")
            @Positive(message = "min must be positive")
            int min) {
        return ApiResponse.ok(min);
    }

    @GetMapping("/items/{id}")
    public ApiResponse<Long> pathTypeMismatch(@PathVariable Long id) {
        return ApiResponse.ok(id);
    }

    @GetMapping("/required-param")
    public ApiResponse<String> requiredParam(@RequestParam String keyword) {
        return ApiResponse.ok(keyword);
    }

    @GetMapping("/business-rule")
    public ApiResponse<Void> businessRule() {
        throw new BusinessRuleException("Fee rate out of allowed range");
    }

    @GetMapping("/auth-error")
    public ApiResponse<Void> authError() {
        throw new BadCredentialsException("Invalid credentials for user secret-admin");
    }

    @GetMapping("/access-denied")
    public ApiResponse<Void> accessDenied() {
        throw new AccessDeniedException("Role USER is forbidden");
    }

    @GetMapping("/not-found")
    public ApiResponse<Void> notFound() {
        throw new ResourceNotFoundException("Apartment TST-404 not found");
    }

    @GetMapping("/conflict")
    public ApiResponse<Void> conflict() {
        throw new ConflictException("Invoice already settled");
    }

    @GetMapping("/lock-failure")
    public ApiResponse<Void> lockFailure() {
        throw new CannotAcquireLockException("Deadlock detected on lock");
    }

    @GetMapping("/rate-limit")
    public ApiResponse<Void> rateLimit() {
        throw new RateLimitExceededException("Too many requests");
    }

    @GetMapping("/unexpected")
    public ApiResponse<Void> unexpected() {
        throw new IllegalStateException("Internal secret-token-value leaked");
    }

    @PostMapping("/mysql-apartment")
    public ApiResponse<String> createApartment(@Valid @RequestBody ApartmentCreatePayload payload) {
        persistenceHelper.createApartmentInNewTransaction(1, payload.code(), payload.area());
        return ApiResponse.ok(payload.code());
    }
}

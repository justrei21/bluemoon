package vn.bluemoon.auth.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.bluemoon.auth.dto.LoginRequest;
import vn.bluemoon.auth.dto.LoginResponse;
import vn.bluemoon.auth.dto.RegisterRequest;
import vn.bluemoon.auth.dto.RegisterResponse;
import vn.bluemoon.auth.service.AuthService;
import vn.bluemoon.common.dto.ApiResponse;
import vn.bluemoon.security.ClientIpResolver;

/**
 * Public authentication endpoints for resident self-registration and JWT login.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final ClientIpResolver clientIpResolver;

    public AuthController(AuthService authService, ClientIpResolver clientIpResolver) {
        this.authService = authService;
        this.clientIpResolver = clientIpResolver;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegisterResponse>> register(@Valid @RequestBody RegisterRequest request) {
        RegisterResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(response, "Registration successful. Waiting for admin approval."));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        String clientIp = clientIpResolver.resolve(httpRequest);
        return ApiResponse.ok(authService.login(request, clientIp), "Login successful");
    }
}

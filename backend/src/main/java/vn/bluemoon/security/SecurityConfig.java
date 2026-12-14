package vn.bluemoon.security;

import jakarta.servlet.DispatcherType;
import java.util.List;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import vn.bluemoon.common.exception.ApiErrorWriter;
import vn.bluemoon.config.AppProperties;

/**
 * Phase 1 Spring Security baseline configuration with stateless JWT, CORS, and rate limiting.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final List<String> ALLOWED_METHODS = List.of(
            "GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
    private static final List<String> ALLOWED_HEADERS = List.of("Authorization", "Content-Type");

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            RateLimitFilter rateLimitFilter,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            SePayWebhookAuthFilter sePayWebhookAuthFilter,
            ApiErrorWriter apiErrorWriter,
            CorsConfigurationSource corsConfigurationSource,
            Environment environment) throws Exception {
        boolean isDevProfile = environment.acceptsProfiles(Profiles.of("dev"));

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> apiErrorWriter.write(
                                response,
                                HttpStatus.UNAUTHORIZED,
                                "UNAUTHORIZED",
                                "Authentication required or invalid credentials"))
                        .accessDeniedHandler((request, response, accessDeniedException) -> apiErrorWriter.write(
                                response,
                                HttpStatus.FORBIDDEN,
                                "FORBIDDEN",
                                "Access denied")))
                .authorizeHttpRequests(auth -> {
                    auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll();
                    // Phase 3 (P3-02): anonymous password reset, guarded by RateLimitFilter and OTP rules.
                    auth.requestMatchers(HttpMethod.POST,
                            "/api/auth/forgot-password", "/api/auth/reset-password").permitAll();
                    // Webhook is authenticated by SePayWebhookAuthFilter (static API key) before this rule runs.
                    auth.requestMatchers(HttpMethod.POST, "/api/webhooks/sepay").permitAll();
                    auth.requestMatchers("/api/admin/**").hasRole("ADMIN");
                    auth.requestMatchers(
                            "/api/fee-units/**",
                            "/api/utility-bills/**",
                            "/api/invoices/**",
                            "/api/bills/**",
                            "/api/payments/**",
                            "/api/contributions/**",
                            "/api/contribution-types/**",
                            "/api/statistics/**").hasRole("ADMIN");
                    auth.requestMatchers(HttpMethod.GET, "/api/me").hasAnyRole("USER", "ADMIN");
                    auth.requestMatchers(HttpMethod.PUT, "/api/me", "/api/me/password").hasAnyRole("USER", "ADMIN");
                    // Phase 2 resident portal: USER only (ADMIN is intentionally rejected with 403).
                    auth.requestMatchers(HttpMethod.GET, "/api/portal/**").hasRole("USER");
                    auth.requestMatchers(HttpMethod.PATCH, "/api/portal/notifications/*/read").hasRole("USER");
                    auth.requestMatchers(
                            HttpMethod.POST,
                            "/api/portal/bills/*/qr",
                            "/api/portal/invoices/*/qr",
                            "/api/portal/contributions/*/qr").hasRole("USER");
                    // Phase 3 (P3-01): residents submit complaints for their own household only.
                    auth.requestMatchers(HttpMethod.POST, "/api/portal/complaints").hasRole("USER");
                    if (isDevProfile) {
                        auth.requestMatchers(
                                HttpMethod.GET,
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html").permitAll();
                    }
                    auth.anyRequest().denyAll();
                })
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(sePayWebhookAuthFilter, JwtAuthenticationFilter.class)
                .addFilterBefore(rateLimitFilter, JwtAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(AppProperties appProperties) {
        List<String> origins = appProperties.getCors().getAllowedOrigins().stream()
                .filter(origin -> origin != null && !origin.isBlank())
                .map(String::trim)
                .toList();
        if (origins.isEmpty() || origins.stream().anyMatch(origin -> origin.contains("*"))) {
            throw new IllegalStateException("app.cors.allowed-origins must contain explicit non-wildcard origins");
        }

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(ALLOWED_METHODS);
        configuration.setAllowedHeaders(ALLOWED_HEADERS);
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public UserDetailsService userDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("Interactive UserDetails lookup is disabled");
        };
    }

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter filter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<SePayWebhookAuthFilter> sePayWebhookAuthFilterRegistration(
            SePayWebhookAuthFilter filter) {
        FilterRegistrationBean<SePayWebhookAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtAuthenticationFilterRegistration(
            JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}

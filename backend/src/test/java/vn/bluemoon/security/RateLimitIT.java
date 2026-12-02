package vn.bluemoon.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.support.AbstractIntegrationTest;

@AutoConfigureMockMvc
class RateLimitIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppProperties appProperties;

    @Test
    void loginEndpoint_exceedingIpLimitReturns429RateLimitedViaApiErrorWriter() throws Exception {
        String ip = "198.51.100.10";
        String otherIp = "198.51.100.11";
        int maxAttempts = appProperties.getRateLimit().getLoginIpMaxAttempts();

        for (int i = 0; i < maxAttempts; i++) {
            mockMvc.perform(post("/api/auth/login").with(remoteIp(ip)))
                    .andExpect(status().isNotFound());
        }

        mockMvc.perform(post("/api/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token-should-not-win")
                        .with(remoteIp(ip)))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.error.fields").isEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        mockMvc.perform(post("/api/auth/login").with(remoteIp(otherIp)))
                .andExpect(status().isNotFound());
    }

    @Test
    void registerEndpoint_exceedingIpLimitReturns429AndDoesNotBlockLoginBucket() throws Exception {
        String ip = "198.51.100.20";
        int maxRequests = appProperties.getRateLimit().getRegisterMaxRequests();

        for (int i = 0; i < maxRequests; i++) {
            mockMvc.perform(post("/api/auth/register").with(remoteIp(ip)))
                    .andExpect(status().isNotFound());
        }

        mockMvc.perform(post("/api/auth/register").with(remoteIp(ip)))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.error.fields").isEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        mockMvc.perform(post("/api/auth/login").with(remoteIp(ip)))
                .andExpect(status().isNotFound());
    }

    private static RequestPostProcessor remoteIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}

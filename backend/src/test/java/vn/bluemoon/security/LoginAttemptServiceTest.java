package vn.bluemoon.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.bluemoon.config.AppProperties;

class LoginAttemptServiceTest {

    private AtomicLong nanos;
    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        this.nanos = new AtomicLong(0L);
        Ticker fakeTicker = nanos::get;

        AppProperties properties = new AppProperties();
        properties.getRateLimit().setLoginMaxAttempts(5);
        properties.getRateLimit().setLoginWindowMinutes(15);

        this.service = new LoginAttemptService(properties, fakeTicker);
    }

    @Test
    void blocksAfterMaxAttempts_andIsolatesByUsernameAndIp() {
        for (int i = 0; i < 4; i++) {
            service.recordFailure("alice", "198.51.100.1");
            assertThat(service.isBlocked("alice", "198.51.100.1")).isFalse();
        }

        service.recordFailure("alice", "198.51.100.1");

        assertThat(service.isBlocked("alice", "198.51.100.1")).isTrue();
        assertThat(service.isBlocked("  ALICE ", "198.51.100.1")).isTrue();
        assertThat(service.isBlocked("alice", "198.51.100.2")).isFalse();
        assertThat(service.isBlocked("bob", "198.51.100.1")).isFalse();
    }

    @Test
    void reset_clearsBlockedCounter() {
        for (int i = 0; i < 5; i++) {
            service.recordFailure("alice", "198.51.100.1");
        }
        assertThat(service.isBlocked("alice", "198.51.100.1")).isTrue();

        service.reset(" ALICE ", "198.51.100.1");

        assertThat(service.isBlocked("alice", "198.51.100.1")).isFalse();
    }

    @Test
    void expiresAfterConfiguredWindowWithoutExtendingOnWrite() {
        for (int i = 0; i < 4; i++) {
            service.recordFailure("alice", "198.51.100.1");
        }
        nanos.addAndGet(Duration.ofMinutes(10).toNanos());
        service.recordFailure("alice", "198.51.100.1");
        assertThat(service.isBlocked("alice", "198.51.100.1")).isTrue();

        nanos.addAndGet(Duration.ofMinutes(6).toNanos());
        assertThat(service.isBlocked("alice", "198.51.100.1")).isFalse();
    }
}

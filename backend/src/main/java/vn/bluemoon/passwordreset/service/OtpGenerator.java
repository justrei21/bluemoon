package vn.bluemoon.passwordreset.service;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/** Generates 6-digit numeric one-time codes from a cryptographically secure RNG. */
@Component
public class OtpGenerator {

    private final SecureRandom random = new SecureRandom();

    public String next() {
        return String.format("%06d", random.nextInt(1_000_000));
    }
}

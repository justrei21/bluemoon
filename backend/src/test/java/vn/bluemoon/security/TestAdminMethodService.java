package vn.bluemoon.security;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * Test-only service verifying method-level {@code @PreAuthorize} enforcement independently of web filters.
 */
@Service
class TestAdminMethodService {

    @PreAuthorize("hasRole('ADMIN')")
    public String executeAdminAction() {
        return "admin-ok";
    }
}

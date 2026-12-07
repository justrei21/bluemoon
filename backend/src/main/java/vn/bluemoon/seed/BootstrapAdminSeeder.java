package vn.bluemoon.seed;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.user.service.UserService;

/**
 * Seeds the initial ADMIN account via {@link UserService#createBootstrapAdmin} when no ADMIN exists.
 */
@Component
public class BootstrapAdminSeeder {

    private final AppProperties appProperties;
    private final UserService userService;

    public BootstrapAdminSeeder(AppProperties appProperties, UserService userService) {
        this.appProperties = appProperties;
        this.userService = userService;
    }

    @Transactional
    public void seedBootstrapAdmin() {
        AppProperties.BootstrapAdmin admin = appProperties.getBootstrapAdmin();
        userService.createBootstrapAdmin(
                admin != null ? admin.getUsername() : null,
                admin != null ? admin.getPassword() : null,
                admin != null ? admin.getFullName() : null,
                admin != null ? admin.getEmail() : null,
                admin != null ? admin.getPhone() : null);
    }
}

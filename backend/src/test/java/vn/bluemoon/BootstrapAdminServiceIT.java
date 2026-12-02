package vn.bluemoon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.support.AbstractIntegrationTest;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;
import vn.bluemoon.user.service.UserService;

@Transactional
class BootstrapAdminServiceIT extends AbstractIntegrationTest {

    @Autowired private EntityManager entityManager;
    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void createBootstrapAdmin_hashesPasswordSetsAdminActive_andIsIdempotentOnRepeatCall() {
        deleteExistingAdmins();

        String rawPassword = "TstBootstrapPass123!";
        Optional<User> createdOpt = userService.createBootstrapAdmin(
                "TST-admin", rawPassword, "TST Ban Quan Tri", "tst-admin@bluemoon.local", "0900000010");

        assertThat(createdOpt).isPresent();
        User created = createdOpt.get();
        entityManager.flush();
        entityManager.clear();

        User reloaded = userRepository.findById(created.getId()).orElseThrow();
        assertThat(reloaded.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(reloaded.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(reloaded.getTokenVersion()).isZero();
        assertThat(reloaded.getPasswordHash()).isNotEqualTo(rawPassword);
        assertThat(passwordEncoder.matches(rawPassword, reloaded.getPasswordHash())).isTrue();

        String originalHash = reloaded.getPasswordHash();

        Optional<User> secondCall = userService.createBootstrapAdmin(
                "TST-admin-second", "DifferentPass999!", "TST Second", "tst-admin-2@bluemoon.local", "0900000011");

        assertThat(secondCall).isEmpty();
        assertThat(userRepository.findAll().stream().filter(u -> u.getRole() == UserRole.ADMIN).count())
                .isEqualTo(1L);
        assertThat(userRepository.findById(created.getId()).orElseThrow().getPasswordHash())
                .isEqualTo(originalHash);
    }

    @Test
    void createBootstrapAdmin_throwsIllegalStateExceptionWhenUsernameOrEmailAlreadyExists() {
        deleteExistingAdmins();

        User residentUser = new User();
        residentUser.setUsername("TST-existing-user");
        residentUser.setPasswordHash(passwordEncoder.encode("UserPass123!"));
        residentUser.setFullName("TST Existing User");
        residentUser.setEmail("tst-existing@bluemoon.local");
        residentUser.setPhone("0900000012");
        residentUser.setRole(UserRole.USER);
        residentUser.setStatus(UserStatus.ACTIVE);
        residentUser.setTokenVersion(0);
        userRepository.save(residentUser);
        entityManager.flush();
        entityManager.clear();

        assertThatThrownBy(() -> userService.createBootstrapAdmin(
                "TST-existing-user", "AdminPass123!", "TST Admin", "tst-new@bluemoon.local", "0900000013"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("username already exists");

        assertThatThrownBy(() -> userService.createBootstrapAdmin(
                "TST-new-admin", "AdminPass123!", "TST Admin", "tst-existing@bluemoon.local", "0900000013"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("email already exists");
    }

    @Test
    void createBootstrapAdmin_rejectsInvalidPasswordWithoutLeakingSecret() {
        deleteExistingAdmins();

        assertThatThrownBy(() -> userService.createBootstrapAdmin(
                "TST-bad-admin", "short", "TST Admin", "tst-bad@bluemoon.local", "0900000014"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOTSTRAP_ADMIN_PASSWORD")
                .hasMessageNotContaining("short");
        assertThat(userRepository.existsByRole(UserRole.ADMIN)).isFalse();
    }

    private void deleteExistingAdmins() {
        List<User> existingAdmins = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.ADMIN)
                .toList();
        if (!existingAdmins.isEmpty()) {
            userRepository.deleteAll(existingAdmins);
            entityManager.flush();
            entityManager.clear();
        }
    }
}

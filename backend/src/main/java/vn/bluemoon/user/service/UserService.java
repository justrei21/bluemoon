package vn.bluemoon.user.service;

import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.config.AppProperties;
import vn.bluemoon.config.SecretValidator;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecretValidator secretValidator;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            SecretValidator secretValidator) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.secretValidator = secretValidator;
    }

    /**
     * Lightweight authentication snapshot containing only eager scalar user fields.
     */
    public record AuthSnapshot(Long id, UserRole role, UserStatus status, int tokenVersion) {
    }

    /**
     * Reads minimal authentication state by user ID without touching lazy associations.
     */
    @Transactional(readOnly = true)
    public Optional<AuthSnapshot> findAuthSnapshotById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return userRepository.findById(id)
                .map(user -> new AuthSnapshot(
                        user.getId(),
                        user.getRole(),
                        user.getStatus(),
                        user.getTokenVersion()));
    }

    /**
     * Creates the initial bootstrap ADMIN account if no ADMIN user exists yet.
     *
     * @return the newly persisted ADMIN user, or empty if an ADMIN already exists
     */
    @Transactional
    public Optional<User> createBootstrapAdmin(
            String username,
            String rawPassword,
            String fullName,
            String email,
            String phone) {
        if (userRepository.existsByRole(UserRole.ADMIN)) {
            return Optional.empty();
        }

        AppProperties.BootstrapAdmin candidate = new AppProperties.BootstrapAdmin();
        candidate.setUsername(username);
        candidate.setPassword(rawPassword);
        candidate.setFullName(fullName);
        candidate.setEmail(email);
        candidate.setPhone(phone);
        secretValidator.validateBootstrapAdmin(candidate);

        String normalizedUsername = username.trim();
        String normalizedEmail = email.trim();
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new IllegalStateException(
                    "Cannot create bootstrap admin: username already exists: " + normalizedUsername);
        }
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalStateException(
                    "Cannot create bootstrap admin: email already exists: " + normalizedEmail);
        }

        User admin = new User();
        admin.setUsername(normalizedUsername);
        admin.setPasswordHash(passwordEncoder.encode(rawPassword));
        admin.setFullName(fullName.trim());
        admin.setEmail(normalizedEmail);
        admin.setPhone(phone.trim());
        admin.setRole(UserRole.ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        admin.setTokenVersion(0);
        admin.setResident(null);

        return Optional.of(userRepository.save(admin));
    }
}

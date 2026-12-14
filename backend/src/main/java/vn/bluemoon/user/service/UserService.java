package vn.bluemoon.user.service;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.common.exception.ConflictException;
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
     * Domain command for self-registration, keeping the user module decoupled from auth DTOs.
     */
    public record RegisterPendingUserCommand(
            String username,
            String rawPassword,
            String fullName,
            String email,
            String phone) {

        public RegisterPendingUserCommand {
            Objects.requireNonNull(username, "username must not be null");
            Objects.requireNonNull(rawPassword, "rawPassword must not be null");
            Objects.requireNonNull(fullName, "fullName must not be null");
            Objects.requireNonNull(email, "email must not be null");
            Objects.requireNonNull(phone, "phone must not be null");
        }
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

    @Transactional(readOnly = true)
    public List<Long> findActiveLinkedPortalUserIds() {
        return userRepository.findAllActiveLinkedPortalUserIds();
    }

    @Transactional(readOnly = true)
    public List<Long> findActiveUserIdsByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return userRepository.findActiveUserIdsByIdIn(ids);
    }

    @Transactional(readOnly = true)
    public List<Long> findActivePortalUserIdsByHouseholdIds(Collection<Long> householdIds) {
        if (householdIds == null || householdIds.isEmpty()) {
            return List.of();
        }
        return userRepository.findActivePortalUserIdsByHouseholdIdIn(householdIds);
    }

    /**
     * Loads a user together with resident, household, and apartment graph for login responses.
     */
    @Transactional(readOnly = true)
    public Optional<User> findWithResidentGraphByUsername(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findWithResidentGraphByUsername(username.trim());
    }

    /**
     * Registers a new resident account with hardcoded {@code USER} role and {@code PENDING} status.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public User registerPendingUser(RegisterPendingUserCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        String normalizedUsername = command.username().trim();
        String normalizedEmail = command.email().trim();
        String normalizedFullName = command.fullName().trim();
        String normalizedPhone = command.phone().trim();

        if (userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new ConflictException("Username already exists");
        }
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("Email already exists");
        }

        User user = new User();
        user.setUsername(normalizedUsername);
        user.setPasswordHash(passwordEncoder.encode(command.rawPassword()));
        user.setFullName(normalizedFullName);
        user.setEmail(normalizedEmail);
        user.setPhone(normalizedPhone);
        user.setRole(UserRole.USER);
        user.setStatus(UserStatus.PENDING);
        user.setTokenVersion(0);
        user.setResident(null);

        return userRepository.saveAndFlush(user);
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

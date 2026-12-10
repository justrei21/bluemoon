package vn.bluemoon.user.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.audit.service.AuditLogService;
import vn.bluemoon.common.dto.PageResponse;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.resident.entity.ResidentStatus;
import vn.bluemoon.resident.service.ResidentQueryService;
import vn.bluemoon.user.dto.ApproveUserRequest;
import vn.bluemoon.user.dto.CreateAdminRequest;
import vn.bluemoon.user.dto.LinkResidentRequest;
import vn.bluemoon.user.dto.OptionalReasonRequest;
import vn.bluemoon.user.dto.UserAdminResponse;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Administrative user management service enforcing last-admin locking order,
 * 1-to-1 resident linking, token revocation on lock, and atomic audit logging.
 */
@Service
public class AdminUserService {

    public static final String ENTITY_TYPE_USER = "USER";
    public static final String ACTION_CREATE_ADMIN = "USER_CREATE_ADMIN";
    public static final String ACTION_APPROVE = "USER_APPROVE";
    public static final String ACTION_REJECT = "USER_REJECT";
    public static final String ACTION_LINK_RESIDENT = "USER_LINK_RESIDENT";
    public static final String ACTION_LOCK = "USER_LOCK";
    public static final String ACTION_UNLOCK = "USER_UNLOCK";

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "username", "fullName", "email", "role", "status", "createdAt", "updatedAt");

    private final UserRepository userRepository;
    private final ResidentQueryService residentQueryService;
    private final AuditLogService auditLogService;
    private final PasswordEncoder passwordEncoder;

    public AdminUserService(
            UserRepository userRepository,
            ResidentQueryService residentQueryService,
            AuditLogService auditLogService,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.residentQueryService = residentQueryService;
        this.auditLogService = auditLogService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserAdminResponse> listUsers(
            UserStatus status,
            UserRole role,
            String keyword,
            int page,
            int size,
            String sortParam) {
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        Pageable pageable = PageRequest.of(page, size, parseSort(sortParam));
        Page<User> result = userRepository.searchAdminUsers(status, role, normalizedKeyword, pageable);
        return PageResponse.from(result, AdminUserService::toAdminResponse);
    }

    @Transactional(readOnly = true)
    public UserAdminResponse getUserById(Long userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        User user = userRepository.findWithResidentGraphById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toAdminResponse(user);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserAdminResponse createAdminUser(Long actorUserId, CreateAdminRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        String normalizedUsername = request.username().trim();
        String normalizedEmail = request.email().trim();
        if (userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new ConflictException("Username already exists");
        }
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("Email already exists");
        }

        User admin = new User();
        admin.setUsername(normalizedUsername);
        admin.setPasswordHash(passwordEncoder.encode(request.password()));
        admin.setFullName(request.fullName().trim());
        admin.setEmail(normalizedEmail);
        admin.setPhone(request.phone().trim());
        admin.setRole(UserRole.ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        admin.setTokenVersion(0);
        admin.setResident(null);

        User saved = userRepository.saveAndFlush(admin);
        logUserAction(actorUserId, ACTION_CREATE_ADMIN, saved.getId(),
                "username", saved.getUsername(),
                "fullName", saved.getFullName(),
                "email", saved.getEmail(),
                "role", saved.getRole().name(),
                "status", saved.getStatus().name());
        return toAdminResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserAdminResponse approveUser(Long actorUserId, Long targetUserId, ApproveUserRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(targetUserId, "targetUserId must not be null");

        User user = userRepository.findByIdForUpdate(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getStatus() != UserStatus.PENDING) {
            throw new ConflictException("Only PENDING users can be approved");
        }

        Long residentId = request != null ? request.residentId() : null;
        if (residentId != null) {
            user.setResident(resolveLinkableResidentForUpdate(residentId, targetUserId));
        }

        user.setStatus(UserStatus.ACTIVE);
        User saved = userRepository.saveAndFlush(user);
        logUserAction(actorUserId, ACTION_APPROVE, saved.getId(),
                "username", saved.getUsername(),
                "previousStatus", UserStatus.PENDING.name(),
                "newStatus", UserStatus.ACTIVE.name(),
                "residentId", residentId);
        return toAdminResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserAdminResponse rejectUser(Long actorUserId, Long targetUserId, OptionalReasonRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(targetUserId, "targetUserId must not be null");

        User user = userRepository.findByIdForUpdate(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getStatus() != UserStatus.PENDING) {
            throw new ConflictException("Only PENDING users can be rejected");
        }

        user.setStatus(UserStatus.REJECTED);
        User saved = userRepository.saveAndFlush(user);
        logUserAction(actorUserId, ACTION_REJECT, saved.getId(),
                "username", saved.getUsername(),
                "previousStatus", UserStatus.PENDING.name(),
                "newStatus", UserStatus.REJECTED.name(),
                "reason", request != null ? request.normalizedReason() : null);
        return toAdminResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserAdminResponse linkResident(Long actorUserId, Long targetUserId, LinkResidentRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(targetUserId, "targetUserId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        User user = userRepository.findByIdForUpdate(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getStatus() == UserStatus.REJECTED) {
            throw new ConflictException("Cannot link resident to a REJECTED account");
        }

        Resident resident = resolveLinkableResidentForUpdate(request.residentId(), targetUserId);
        Long previousResidentId = user.getResident() != null ? user.getResident().getId() : null;
        user.setResident(resident);
        User saved = userRepository.saveAndFlush(user);
        logUserAction(actorUserId, ACTION_LINK_RESIDENT, saved.getId(),
                "username", saved.getUsername(),
                "previousResidentId", previousResidentId,
                "newResidentId", resident.getId());
        return toAdminResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserAdminResponse lockUser(Long actorUserId, Long targetUserId, OptionalReasonRequest request) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(targetUserId, "targetUserId must not be null");

        if (actorUserId.equals(targetUserId)) {
            throw new BusinessRuleException("Cannot lock your own account");
        }

        List<User> activeAdmins = userRepository.findAllByRoleAndStatusForUpdateOrderByIdAsc(
                UserRole.ADMIN, UserStatus.ACTIVE);
        User target = activeAdmins.stream()
                .filter(u -> u.getId().equals(targetUserId))
                .findFirst()
                .orElse(null);

        if (target != null && activeAdmins.size() <= 1) {
            throw new BusinessRuleException("Cannot lock the last active admin account");
        }
        if (activeAdmins.stream().noneMatch(u -> u.getId().equals(actorUserId))) {
            throw new InsufficientAuthenticationException("Authenticated admin account is no longer active");
        }

        if (target == null) {
            target = userRepository.findByIdForUpdate(targetUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found"));
            if (target.getStatus() != UserStatus.ACTIVE) {
                throw new ConflictException("Only ACTIVE users can be locked");
            }
        }

        target.setStatus(UserStatus.LOCKED);
        target.setTokenVersion(target.getTokenVersion() + 1);
        User saved = userRepository.saveAndFlush(target);
        logUserAction(actorUserId, ACTION_LOCK, saved.getId(),
                "username", saved.getUsername(),
                "role", saved.getRole().name(),
                "previousStatus", UserStatus.ACTIVE.name(),
                "newStatus", UserStatus.LOCKED.name(),
                "tokenVersion", saved.getTokenVersion(),
                "reason", request != null ? request.normalizedReason() : null);
        return toAdminResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserAdminResponse unlockUser(Long actorUserId, Long targetUserId) {
        Objects.requireNonNull(actorUserId, "actorUserId must not be null");
        Objects.requireNonNull(targetUserId, "targetUserId must not be null");

        User user = userRepository.findByIdForUpdate(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (user.getStatus() != UserStatus.LOCKED) {
            throw new ConflictException("Only LOCKED users can be unlocked");
        }

        user.setStatus(UserStatus.ACTIVE);
        User saved = userRepository.saveAndFlush(user);
        logUserAction(actorUserId, ACTION_UNLOCK, saved.getId(),
                "username", saved.getUsername(),
                "role", saved.getRole().name(),
                "previousStatus", UserStatus.LOCKED.name(),
                "newStatus", UserStatus.ACTIVE.name());
        return toAdminResponse(saved);
    }

    private void logUserAction(Long actorUserId, String action, Long entityId, Object... kvPairs) {
        Map<String, Object> detail = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            detail.put(String.valueOf(kvPairs[i]), kvPairs[i + 1]);
        }
        auditLogService.log(actorUserId, action, ENTITY_TYPE_USER, entityId, detail);
    }

    private Resident resolveLinkableResidentForUpdate(Long residentId, Long targetUserId) {
        Resident resident = residentQueryService.findByIdForUpdate(residentId)
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found"));
        if (resident.getStatus() != ResidentStatus.ACTIVE) {
            throw new BusinessRuleException("Resident must be ACTIVE to link to an account");
        }
        if (userRepository.existsByResidentIdAndIdNot(residentId, targetUserId)) {
            throw new ConflictException("Resident is already linked to another user");
        }
        return resident;
    }

    private static Sort parseSort(String sortParam) {
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        }
        String[] parts = sortParam.split(",", -1);
        if (parts.length > 2) {
            throw new BusinessRuleException("Invalid sort format. Expected 'field,asc' or 'field,desc'");
        }
        String field = parts[0].trim();
        if (!ALLOWED_SORT_FIELDS.contains(field)) {
            throw new BusinessRuleException("Unsupported sort field: " + field);
        }
        Sort.Direction direction = parseDirection(parts.length == 2 ? parts[1].trim() : "asc");
        return "id".equals(field)
                ? Sort.by(new Sort.Order(direction, "id"))
                : Sort.by(new Sort.Order(direction, field), Sort.Order.desc("id"));
    }

    private static Sort.Direction parseDirection(String rawDir) {
        return switch (rawDir.toLowerCase(Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new BusinessRuleException("Unsupported sort direction: " + rawDir);
        };
    }

    private static UserAdminResponse toAdminResponse(User user) {
        Resident resident = user.getResident();
        boolean hasResident = resident != null && !resident.isDeleted();
        Household household = hasResident ? resident.getHousehold() : null;
        boolean hasHousehold = household != null && !household.isDeleted();
        Apartment apartment = hasHousehold ? household.getApartment() : null;
        boolean hasApartment = apartment != null && !apartment.isDeleted();

        return new UserAdminResponse(
                user.getId(), user.getUsername(), user.getFullName(), user.getEmail(), user.getPhone(),
                user.getRole(), user.getStatus(), user.getTokenVersion(),
                hasResident ? resident.getId() : null,
                hasResident ? resident.getFullName() : null,
                hasHousehold ? household.getId() : null,
                hasApartment ? apartment.getCode() : null,
                user.getCreatedAt(), user.getUpdatedAt());
    }
}

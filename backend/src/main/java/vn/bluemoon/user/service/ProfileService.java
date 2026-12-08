package vn.bluemoon.user.service;

import java.util.Objects;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.bluemoon.apartment.entity.Apartment;
import vn.bluemoon.common.exception.BusinessRuleException;
import vn.bluemoon.common.exception.ConflictException;
import vn.bluemoon.common.exception.ResourceNotFoundException;
import vn.bluemoon.household.entity.Household;
import vn.bluemoon.resident.entity.Resident;
import vn.bluemoon.user.dto.ChangePasswordRequest;
import vn.bluemoon.user.dto.UpdateProfileRequest;
import vn.bluemoon.user.dto.UserProfileResponse;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.repository.UserRepository;

/**
 * Self-service profile and password operations for the currently authenticated user.
 */
@Service
public class ProfileService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public ProfileService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getMyProfile(Long userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        User user = userRepository.findWithResidentGraphById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return toUserProfileResponse(user);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserProfileResponse updateMyProfile(Long userId, UpdateProfileRequest request) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String normalizedEmail = request.email().trim();
        if (userRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, userId)) {
            throw new ConflictException("Email already exists");
        }

        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setPhone(request.phone().trim());

        User saved = userRepository.saveAndFlush(user);
        return toUserProfileResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void changeMyPassword(Long userId, ChangePasswordRequest request) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(request, "request must not be null");

        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("Current password is incorrect");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.saveAndFlush(user);
    }

    /**
     * Maps a loaded {@link User} entity (with resident graph initialized or inside an active transaction)
     * into {@link UserProfileResponse}, clearing links whose targets are missing or soft-deleted.
     */
    public static UserProfileResponse toUserProfileResponse(User user) {
        Objects.requireNonNull(user, "user must not be null");

        Long residentId = null;
        Long householdId = null;
        String apartmentCode = null;

        Resident resident = user.getResident();
        if (resident != null && !resident.isDeleted()) {
            residentId = resident.getId();
            Household household = resident.getHousehold();
            if (household != null && !household.isDeleted()) {
                householdId = household.getId();
                Apartment apartment = household.getApartment();
                if (apartment != null && !apartment.isDeleted()) {
                    apartmentCode = apartment.getCode();
                }
            }
        }

        return new UserProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole(),
                user.getStatus(),
                residentId,
                householdId,
                apartmentCode,
                user.getCreatedAt(),
                user.getUpdatedAt());
    }
}

package vn.bluemoon.user.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.bluemoon.user.entity.User;
import vn.bluemoon.user.entity.UserRole;
import vn.bluemoon.user.entity.UserStatus;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    boolean existsByResidentId(Long residentId);

    boolean existsByResidentIdAndIdNot(Long residentId, Long id);

    boolean existsByRole(UserRole role);

    @Query(
            value = """
                    SELECT u FROM User u
                    LEFT JOIN FETCH u.resident r
                    LEFT JOIN FETCH r.household h
                    LEFT JOIN FETCH h.apartment a
                    WHERE (:status IS NULL OR u.status = :status)
                      AND (:role IS NULL OR u.role = :role)
                      AND (
                            :keyword IS NULL
                            OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                      )
                    """,
            countQuery = """
                    SELECT COUNT(u) FROM User u
                    WHERE (:status IS NULL OR u.status = :status)
                      AND (:role IS NULL OR u.role = :role)
                      AND (
                            :keyword IS NULL
                            OR LOWER(u.username) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                      )
                    """)
    Page<User> searchAdminUsers(
            @Param("status") UserStatus status,
            @Param("role") UserRole role,
            @Param("keyword") String keyword,
            Pageable pageable);

    @Query("""
            SELECT u FROM User u
            LEFT JOIN FETCH u.resident r
            LEFT JOIN FETCH r.household h
            LEFT JOIN FETCH h.apartment a
            WHERE u.id = :id
            """)
    Optional<User> findWithResidentGraphById(@Param("id") Long id);

    @Query("""
            SELECT u FROM User u
            LEFT JOIN FETCH u.resident r
            LEFT JOIN FETCH r.household h
            LEFT JOIN FETCH h.apartment a
            WHERE LOWER(u.username) = LOWER(:username)
            """)
    Optional<User> findWithResidentGraphByUsername(@Param("username") String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.role = :role AND u.status = :status ORDER BY u.id ASC")
    List<User> findAllByRoleAndStatusForUpdateOrderByIdAsc(
            @Param("role") UserRole role,
            @Param("status") UserStatus status);

    @Query("""
            SELECT u.id FROM User u
            JOIN u.resident r
            JOIN r.household h
            JOIN h.apartment a
            WHERE u.role = vn.bluemoon.user.entity.UserRole.USER
              AND u.status = vn.bluemoon.user.entity.UserStatus.ACTIVE
              AND r.deleted = false
              AND r.status = vn.bluemoon.resident.entity.ResidentStatus.ACTIVE
              AND h.deleted = false
              AND h.status = vn.bluemoon.household.entity.HouseholdStatus.ACTIVE
              AND a.deleted = false
            ORDER BY u.id ASC
            """)
    List<Long> findAllActiveLinkedPortalUserIds();

    @Query("""
            SELECT u.id FROM User u
            WHERE u.id IN :ids
              AND u.role = vn.bluemoon.user.entity.UserRole.USER
              AND u.status = vn.bluemoon.user.entity.UserStatus.ACTIVE
            ORDER BY u.id ASC
            """)
    List<Long> findActiveUserIdsByIdIn(@Param("ids") Collection<Long> ids);

    @Query("""
            SELECT DISTINCT u.id FROM User u
            JOIN u.resident r
            JOIN r.household h
            JOIN h.apartment a
            WHERE u.role = vn.bluemoon.user.entity.UserRole.USER
              AND u.status = vn.bluemoon.user.entity.UserStatus.ACTIVE
              AND r.deleted = false
              AND r.status = vn.bluemoon.resident.entity.ResidentStatus.ACTIVE
              AND h.deleted = false
              AND h.status = vn.bluemoon.household.entity.HouseholdStatus.ACTIVE
              AND a.deleted = false
              AND h.id IN :householdIds
            ORDER BY u.id ASC
            """)
    List<Long> findActivePortalUserIdsByHouseholdIdIn(@Param("householdIds") Collection<Long> householdIds);
}

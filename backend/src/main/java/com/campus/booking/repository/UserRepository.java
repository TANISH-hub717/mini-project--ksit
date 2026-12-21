package com.campus.booking.repository;

import com.campus.booking.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByFirebaseUid(String firebaseUid);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByStaffIdIgnoreCase(String staffId);
    long countByRole(String role);
    List<User> findByRoleOrderByCreatedAtDesc(String role);
    List<User> findByRoleAndIsActiveTrue(String role);

    @Query("SELECT COUNT(u) FROM User u WHERE u.department IS NOT NULL " +
           "AND LOWER(TRIM(u.department)) = LOWER(TRIM(:department)) " +
           "AND u.email NOT LIKE '%@campus.deleted'")
    long countByDepartmentName(@Param("department") String department);

    @Query("SELECT COUNT(u) FROM User u WHERE u.designation IS NOT NULL " +
           "AND LOWER(TRIM(u.designation)) = LOWER(TRIM(:designation)) " +
           "AND u.email NOT LIKE '%@campus.deleted'")
    long countByDesignationTitle(@Param("designation") String designation);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.department = :newDepartment WHERE u.department IS NOT NULL " +
           "AND LOWER(TRIM(u.department)) = LOWER(TRIM(:oldDepartment)) " +
           "AND u.email NOT LIKE '%@campus.deleted'")
    int updateDepartmentName(@Param("oldDepartment") String oldDepartment,
                             @Param("newDepartment") String newDepartment);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.designation = :newDesignation WHERE u.designation IS NOT NULL " +
           "AND LOWER(TRIM(u.designation)) = LOWER(TRIM(:oldDesignation)) " +
           "AND u.email NOT LIKE '%@campus.deleted'")
    int updateDesignationTitle(@Param("oldDesignation") String oldDesignation,
                               @Param("newDesignation") String newDesignation);

    @Query("SELECT u FROM User u WHERE u.role = 'ROLE_FACULTY' AND (" +
           ":query IS NULL OR :query = '' OR " +
           "LOWER(u.fullName) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "LOWER(u.department) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "LOWER(u.designation) LIKE LOWER(CONCAT('%', :query, '%')) OR " +
           "(u.staffId IS NOT NULL AND LOWER(u.staffId) LIKE LOWER(CONCAT('%', :query, '%')))" +
           ") ORDER BY u.createdAt DESC")
    List<User> searchFaculty(@Param("query") String query);
}

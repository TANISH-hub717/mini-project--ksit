package com.campus.booking.repository;

import com.campus.booking.entity.DepartmentCell;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DepartmentCellRepository extends JpaRepository<DepartmentCell, Long> {
    List<DepartmentCell> findAllByIsActiveTrueOrderByDisplayOrderAscNameAsc();
    List<DepartmentCell> findAllByOrderByDisplayOrderAscNameAsc();
    Optional<DepartmentCell> findByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCase(String name);
    List<DepartmentCell> findByNameContainingIgnoreCaseAndIsActiveTrueOrderByDisplayOrderAscNameAsc(String query);

    @Query("SELECT COALESCE(MAX(d.displayOrder), -1) FROM DepartmentCell d")
    int findMaxDisplayOrder();
}

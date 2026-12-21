package com.campus.booking.service;

import com.campus.booking.dto.DepartmentCellRequest;
import com.campus.booking.dto.DepartmentCellResponse;
import com.campus.booking.entity.DepartmentCell;
import com.campus.booking.entity.User;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.DepartmentCellRepository;
import com.campus.booking.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DepartmentCellService {

    private final DepartmentCellRepository departmentCellRepository;
    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;

    @Autowired
    public DepartmentCellService(DepartmentCellRepository departmentCellRepository,
                                 UserRepository userRepository,
                                 BookingRepository bookingRepository) {
        this.departmentCellRepository = departmentCellRepository;
        this.userRepository = userRepository;
        this.bookingRepository = bookingRepository;
    }

    public DepartmentCellService(DepartmentCellRepository departmentCellRepository) {
        this(departmentCellRepository, null, null);
    }

    @Transactional(readOnly = true)
    public List<DepartmentCellResponse> getAllActiveDepartments() {
        return departmentCellRepository.findAllByIsActiveTrueOrderByDisplayOrderAscNameAsc()
                .stream()
                .map(DepartmentCellResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<DepartmentCellResponse> getAllDepartmentsAdmin() {
        return departmentCellRepository.findAllByOrderByDisplayOrderAscNameAsc()
                .stream()
                .map(this::toAdminResponse)
                .collect(Collectors.toList());
    }

    private DepartmentCellResponse toAdminResponse(DepartmentCell dept) {
        DepartmentCellResponse res = DepartmentCellResponse.fromEntity(dept);
        if (res != null && userRepository != null && bookingRepository != null) {
            res.setUserCount(userRepository.countByDepartmentName(dept.getName()));
            res.setBookingCount(bookingRepository.countByDepartmentCellId(dept.getId()));
        }
        return res;
    }

    @Transactional(readOnly = true)
    public DepartmentCellResponse getDepartmentById(Long id) {
        DepartmentCell dept = departmentCellRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department or Cell not found with ID: " + id));
        return DepartmentCellResponse.fromEntity(dept);
    }

    @Transactional
    public DepartmentCellResponse createDepartment(DepartmentCellRequest req, User createdBy) {
        String normalized = DepartmentCell.normalizeName(req.getName());
        if (normalized == null || normalized.isBlank()) {
            throw new BadRequestException("Department or cell name cannot be empty");
        }

        // Check if already exists (case-insensitive)
        Optional<DepartmentCell> existing = departmentCellRepository.findByNameIgnoreCase(normalized);
        if (existing.isPresent()) {
            DepartmentCell dept = existing.get();
            if (!Boolean.TRUE.equals(dept.getIsActive())) {
                dept.setIsActive(true);
                return DepartmentCellResponse.fromEntity(departmentCellRepository.save(dept));
            }
            // Return existing already persisted entry
            return DepartmentCellResponse.fromEntity(dept);
        }

        DepartmentCell newDept = new DepartmentCell(
                normalized,
                req.getType(),
                req.getDescription() != null ? req.getDescription().trim() : null,
                createdBy
        );
        newDept.setDisplayOrder(departmentCellRepository.findMaxDisplayOrder() + 1);

        DepartmentCell saved = departmentCellRepository.save(newDept);
        return DepartmentCellResponse.fromEntity(saved);
    }

    @Transactional
    public List<DepartmentCellResponse> reorderDepartments(List<Long> orderedIds) {
        if (orderedIds == null || orderedIds.isEmpty()) {
            throw new BadRequestException("Ordered department IDs are required");
        }
        List<DepartmentCell> all = departmentCellRepository.findAllByOrderByDisplayOrderAscNameAsc();
        Map<Long, DepartmentCell> byId = new HashMap<>();
        for (DepartmentCell item : all) {
            byId.put(item.getId(), item);
        }

        Set<Long> seen = new HashSet<>();
        int index = 0;
        for (Long id : orderedIds) {
            if (id != null && seen.add(id)) {
                DepartmentCell item = byId.get(id);
                if (item != null) {
                    item.setDisplayOrder(index++);
                }
            }
        }
        for (DepartmentCell item : all) {
            if (seen.add(item.getId())) {
                item.setDisplayOrder(index++);
            }
        }

        departmentCellRepository.saveAll(all);
        return getAllDepartmentsAdmin();
    }

    @Transactional
    public DepartmentCellResponse updateDepartment(Long id, DepartmentCellRequest req) {
        DepartmentCell dept = departmentCellRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department or Cell not found with ID: " + id));

        String normalized = DepartmentCell.normalizeName(req.getName());
        if (normalized == null || normalized.isBlank()) {
            throw new BadRequestException("Department name cannot be blank");
        }

        String previousName = dept.getName();
        if (!previousName.equalsIgnoreCase(normalized) &&
                departmentCellRepository.existsByNameIgnoreCase(normalized)) {
            throw new BadRequestException("A department or cell with name '" + normalized + "' already exists");
        }

        dept.setName(normalized);
        if (req.getType() != null) {
            dept.setType(req.getType());
        }
        dept.setDescription(req.getDescription() != null ? req.getDescription().trim() : null);

        DepartmentCell updated = departmentCellRepository.save(dept);
        if (userRepository != null && !previousName.equals(normalized)) {
            userRepository.updateDepartmentName(previousName, normalized);
        }
        return toAdminResponse(updated);
    }

    @Transactional
    public DepartmentCellResponse toggleActive(Long id) {
        DepartmentCell dept = departmentCellRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department or Cell not found with ID: " + id));

        dept.setIsActive(!Boolean.TRUE.equals(dept.getIsActive()));
        DepartmentCell updated = departmentCellRepository.save(dept);
        return toAdminResponse(updated);
    }

    @Transactional
    public void deleteDepartment(Long id, Long reassignToId) {
        DepartmentCell dept = departmentCellRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department or Cell not found with ID: " + id));

        long userRefs = userRepository != null ? userRepository.countByDepartmentName(dept.getName()) : 0L;
        long bookingRefs = bookingRepository != null ? bookingRepository.countByDepartmentCellId(id) : 0L;

        if (userRefs > 0 || bookingRefs > 0) {
            if (reassignToId == null) {
                throw new BadRequestException(
                        "Cannot delete \"" + dept.getName() + "\" because it is referenced by "
                                + userRefs + " faculty/user account(s) and " + bookingRefs
                                + " booking(s). Deactivate it or select a replacement department to reassign those records."
                );
            }
            if (reassignToId.equals(id)) {
                throw new BadRequestException("Replacement department must be different from the department being deleted.");
            }
            DepartmentCell replacement = departmentCellRepository.findById(reassignToId)
                    .orElseThrow(() -> new ResourceNotFoundException("Replacement department not found with ID: " + reassignToId));
            if (!Boolean.TRUE.equals(replacement.getIsActive())) {
                throw new BadRequestException("Replacement department must be active.");
            }
            if (userRepository != null && userRefs > 0) {
                userRepository.updateDepartmentName(dept.getName(), replacement.getName());
            }
            if (bookingRepository != null && bookingRefs > 0) {
                bookingRepository.reassignDepartmentCell(id, replacement);
            }
        }

        departmentCellRepository.delete(dept);
    }
}

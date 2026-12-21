package com.campus.booking.service;

import com.campus.booking.dto.DesignationRequest;
import com.campus.booking.dto.DesignationResponse;
import com.campus.booking.entity.Designation;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.DesignationRepository;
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
public class DesignationService {

    private final DesignationRepository designationRepository;
    private final UserRepository userRepository;

    @Autowired
    public DesignationService(DesignationRepository designationRepository, UserRepository userRepository) {
        this.designationRepository = designationRepository;
        this.userRepository = userRepository;
    }

    public DesignationService(DesignationRepository designationRepository) {
        this(designationRepository, null);
    }

    @Transactional(readOnly = true)
    public List<DesignationResponse> getActiveDesignations() {
        return designationRepository.findByIsActiveTrueOrderByDisplayOrderAscTitleAsc().stream()
                .map(DesignationResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<DesignationResponse> getAllDesignations() {
        return designationRepository.findAllByOrderByDisplayOrderAscTitleAsc().stream()
                .map(this::toAdminResponse)
                .collect(Collectors.toList());
    }

    private DesignationResponse toAdminResponse(Designation entity) {
        DesignationResponse res = DesignationResponse.fromEntity(entity);
        if (res != null && userRepository != null) {
            res.setUserCount(userRepository.countByDesignationTitle(entity.getTitle()));
        }
        return res;
    }

    @Transactional
    public DesignationResponse createDesignation(DesignationRequest req) {
        String cleanTitle = req.getTitle() != null ? req.getTitle().trim() : "";
        if (cleanTitle.isBlank()) {
            throw new BadRequestException("Designation title is required");
        }

        Optional<Designation> existingOpt = designationRepository.findByTitleIgnoreCase(cleanTitle);
        if (existingOpt.isPresent()) {
            Designation existing = existingOpt.get();
            if (!Boolean.TRUE.equals(existing.getIsActive())) {
                existing.setIsActive(true);
                return DesignationResponse.fromEntity(designationRepository.save(existing));
            }
            // Return existing active designation smoothly to avoid blocking inline creation
            return DesignationResponse.fromEntity(existing);
        }

        Designation designation = new Designation(cleanTitle, req.getDescription());
        designation.setDisplayOrder(designationRepository.findMaxDisplayOrder() + 1);
        Designation saved = designationRepository.save(designation);
        return DesignationResponse.fromEntity(saved);
    }

    @Transactional
    public List<DesignationResponse> reorderDesignations(List<Long> orderedIds) {
        if (orderedIds == null || orderedIds.isEmpty()) {
            throw new BadRequestException("Ordered designation IDs are required");
        }
        List<Designation> all = designationRepository.findAllByOrderByDisplayOrderAscTitleAsc();
        Map<Long, Designation> byId = new HashMap<>();
        for (Designation item : all) {
            byId.put(item.getId(), item);
        }

        Set<Long> seen = new HashSet<>();
        int index = 0;
        for (Long id : orderedIds) {
            if (id != null && seen.add(id)) {
                Designation item = byId.get(id);
                if (item != null) {
                    item.setDisplayOrder(index++);
                }
            }
        }
        for (Designation item : all) {
            if (seen.add(item.getId())) {
                item.setDisplayOrder(index++);
            }
        }

        designationRepository.saveAll(all);
        return getAllDesignations();
    }

    @Transactional
    public DesignationResponse updateDesignation(Long id, DesignationRequest req) {
        Designation designation = designationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Designation not found with ID: " + id));

        String cleanTitle = req.getTitle() != null ? req.getTitle().trim() : "";
        if (cleanTitle.isBlank()) {
            throw new BadRequestException("Designation title is required");
        }

        Optional<Designation> conflict = designationRepository.findByTitleIgnoreCase(cleanTitle);
        if (conflict.isPresent() && !conflict.get().getId().equals(id)) {
            throw new BadRequestException("Another designation with this title already exists");
        }

        String previousTitle = designation.getTitle();
        designation.setTitle(cleanTitle);
        if (req.getDescription() != null) {
            designation.setDescription(req.getDescription().trim());
        }

        Designation saved = designationRepository.save(designation);
        if (userRepository != null && !previousTitle.equals(cleanTitle)) {
            userRepository.updateDesignationTitle(previousTitle, cleanTitle);
        }
        return toAdminResponse(saved);
    }

    @Transactional
    public DesignationResponse toggleActive(Long id) {
        Designation designation = designationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Designation not found with ID: " + id));

        designation.setIsActive(!Boolean.TRUE.equals(designation.getIsActive()));
        return toAdminResponse(designationRepository.save(designation));
    }

    @Transactional
    public void deleteDesignation(Long id, Long reassignToId) {
        Designation designation = designationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Designation not found with ID: " + id));

        long userRefs = userRepository != null ? userRepository.countByDesignationTitle(designation.getTitle()) : 0L;
        if (userRefs > 0) {
            if (reassignToId == null) {
                throw new BadRequestException(
                        "Cannot delete \"" + designation.getTitle() + "\" because it is referenced by "
                                + userRefs + " faculty/user account(s). Deactivate it or select a replacement designation to reassign those accounts."
                );
            }
            if (reassignToId.equals(id)) {
                throw new BadRequestException("Replacement designation must be different from the designation being deleted.");
            }
            Designation replacement = designationRepository.findById(reassignToId)
                    .orElseThrow(() -> new ResourceNotFoundException("Replacement designation not found with ID: " + reassignToId));
            if (!Boolean.TRUE.equals(replacement.getIsActive())) {
                throw new BadRequestException("Replacement designation must be active.");
            }
            if (userRepository != null) {
                userRepository.updateDesignationTitle(designation.getTitle(), replacement.getTitle());
            }
        }

        designationRepository.delete(designation);
    }
}

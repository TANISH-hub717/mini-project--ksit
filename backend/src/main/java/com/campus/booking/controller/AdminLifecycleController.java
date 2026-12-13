package com.campus.booking.controller;

import com.campus.booking.dto.*;
import com.campus.booking.entity.ChangeRequestStatus;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.BookingLifecycleService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminLifecycleController {

    private final BookingLifecycleService lifecycleService;
    private final com.campus.booking.service.EventHistoryService eventHistoryService;

    public AdminLifecycleController(BookingLifecycleService lifecycleService,
                                    com.campus.booking.service.EventHistoryService eventHistoryService) {
        this.lifecycleService = lifecycleService;
        this.eventHistoryService = eventHistoryService;
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<ApiResponse<List<EventHistoryResponse>>> getAuditLogs() {
        return ResponseEntity.ok(ApiResponse.ok(eventHistoryService.getAllAuditLogs()));
    }

    @GetMapping("/change-requests")
    public ResponseEntity<ApiResponse<List<EventChangeRequestResponse>>> getChangeRequests(
            @RequestParam(required = false) ChangeRequestStatus status) {

        List<EventChangeRequestResponse> list = lifecycleService.getAdminChangeRequests(status);
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @PutMapping("/change-requests/{requestId}/review")
    public ResponseEntity<ApiResponse<EventChangeRequestResponse>> reviewChangeRequest(
            @PathVariable Long requestId,
            @Valid @RequestBody ChangeRequestReviewDto request,
            @AuthenticationPrincipal UserPrincipal principal) {

        EventChangeRequestResponse reviewed = lifecycleService.reviewChangeRequest(requestId, request, principal.getUser());
        String msg = "Change request " + reviewed.getStatus().name().toLowerCase() + " successfully";
        return ResponseEntity.ok(ApiResponse.ok(msg, reviewed));
    }

    @PutMapping("/bookings/{id}/direct-manage")
    public ResponseEntity<ApiResponse<BookingResponse>> directManageBooking(
            @PathVariable Long id,
            @Valid @RequestBody AdminDirectBookingUpdateRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        BookingResponse updated = lifecycleService.adminDirectManage(id, request, principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok("Event updated by administrator", updated));
    }
}

package com.campus.booking.controller;

import com.campus.booking.dto.*;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.BookingLifecycleService;
import com.campus.booking.service.EventHistoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/bookings")
public class BookingLifecycleController {

    private final BookingLifecycleService lifecycleService;
    private final EventHistoryService eventHistoryService;

    public BookingLifecycleController(BookingLifecycleService lifecycleService,
                                      EventHistoryService eventHistoryService) {
        this.lifecycleService = lifecycleService;
        this.eventHistoryService = eventHistoryService;
    }

    @PutMapping("/{id}/details")
    public ResponseEntity<ApiResponse<BookingResponse>> updateEventDetails(
            @PathVariable Long id,
            @Valid @RequestBody BookingDetailsUpdateRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        BookingResponse updated = lifecycleService.updateNonResourceDetails(id, request, principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok("Event details updated successfully", updated));
    }

    @PostMapping("/{id}/change-requests")
    public ResponseEntity<ApiResponse<EventChangeRequestResponse>> submitChangeRequest(
            @PathVariable Long id,
            @Valid @RequestBody EventChangeRequestCreateDto request,
            @AuthenticationPrincipal UserPrincipal principal) {

        EventChangeRequestResponse created = lifecycleService.submitChangeRequest(id, request, principal.getUser());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Event change request submitted successfully", created));
    }

    @GetMapping("/{id}/change-requests")
    public ResponseEntity<ApiResponse<List<EventChangeRequestResponse>>> getBookingChangeRequests(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {

        boolean isAdmin = principal.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        List<EventChangeRequestResponse> list = lifecycleService.getBookingChangeRequests(id, principal.getUser(), isAdmin);
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @GetMapping("/change-requests/my")
    public ResponseEntity<ApiResponse<List<EventChangeRequestResponse>>> getMyChangeRequests(
            @AuthenticationPrincipal UserPrincipal principal) {

        List<EventChangeRequestResponse> list = lifecycleService.getMyChangeRequests(principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<ApiResponse<List<EventHistoryResponse>>> getEventHistory(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {

        boolean isAdmin = principal.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        List<EventHistoryResponse> history = eventHistoryService.getHistoryForBooking(id, principal.getUser(), isAdmin);
        return ResponseEntity.ok(ApiResponse.ok(history));
    }
}

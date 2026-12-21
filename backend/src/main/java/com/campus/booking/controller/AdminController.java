package com.campus.booking.controller;

import com.campus.booking.dto.AdminStatsResponse;
import com.campus.booking.dto.AdminTransferRequest;
import com.campus.booking.dto.AdminTransferTargetCheckResponse;
import com.campus.booking.dto.ApiResponse;
import com.campus.booking.dto.AuthResponse;
import com.campus.booking.dto.BookingApprovalRequest;
import com.campus.booking.dto.BookingResponse;
import com.campus.booking.dto.VerifyCodeRequest;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.AuthService;
import com.campus.booking.service.BookingService;
import com.campus.booking.service.EmailVerificationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final BookingService bookingService;
    private final AuthService authService;
    private final EmailVerificationService emailVerificationService;

    public AdminController(BookingService bookingService,
                           AuthService authService,
                           EmailVerificationService emailVerificationService) {
        this.bookingService = bookingService;
        this.authService = authService;
        this.emailVerificationService = emailVerificationService;
    }

    @GetMapping("/bookings")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> getAllBookings() {
        List<BookingResponse> list = bookingService.getAllBookingsAdmin();
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @PutMapping("/bookings/{id}/review")
    public ResponseEntity<ApiResponse<BookingResponse>> reviewBooking(
            @PathVariable Long id,
            @Valid @RequestBody BookingApprovalRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        BookingResponse response = bookingService.reviewBooking(id, request, principal.getUser());
        String action = request.getStatus().name();
        return ResponseEntity.ok(ApiResponse.ok("Booking request " + action.toLowerCase() + " successfully", response));
    }

    @PutMapping("/bookings/{id}/cancel")
    public ResponseEntity<ApiResponse<BookingResponse>> adminCancelBooking(
            @PathVariable Long id,
            @RequestBody(required = false) com.campus.booking.dto.AdminCancelRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        String reason = request != null ? request.getReason() : null;
        BookingResponse response = bookingService.cancelBooking(id, principal.getUser(), true, reason);
        return ResponseEntity.ok(ApiResponse.ok("Booking cancelled by administrator", response));
    }

    @GetMapping("/dashboard/stats")
    public ResponseEntity<ApiResponse<AdminStatsResponse>> getDashboardStats() {
        AdminStatsResponse stats = bookingService.getAdminStats();
        return ResponseEntity.ok(ApiResponse.ok(stats));
    }

    @GetMapping("/faculty")
    public ResponseEntity<ApiResponse<List<com.campus.booking.dto.FacultyResponse>>> getFacultyList(
            @RequestParam(required = false) String query) {
        List<com.campus.booking.dto.FacultyResponse> list = bookingService.getFacultyList(query);
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @GetMapping("/faculty/{id}")
    public ResponseEntity<ApiResponse<com.campus.booking.dto.FacultyResponse>> getFacultyById(@PathVariable Long id) {
        com.campus.booking.dto.FacultyResponse faculty = bookingService.getFacultyById(id);
        return ResponseEntity.ok(ApiResponse.ok(faculty));
    }

    @PutMapping("/faculty/{id}/approve")
    public ResponseEntity<ApiResponse<com.campus.booking.dto.FacultyResponse>> approveFacultyMember(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        com.campus.booking.dto.FacultyResponse approved = authService.approveFacultyByAdmin(id, principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok("Faculty registration approved successfully", approved));
    }

    @PutMapping("/faculty/{id}/reject")
    public ResponseEntity<ApiResponse<com.campus.booking.dto.FacultyResponse>> rejectFacultyMember(
            @PathVariable Long id,
            @RequestBody(required = false) java.util.Map<String, String> body,
            @AuthenticationPrincipal UserPrincipal principal) {
        String reason = body != null ? body.get("reason") : null;
        com.campus.booking.dto.FacultyResponse rejected = authService.rejectFacultyByAdmin(id, reason, principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok("Faculty registration declined", rejected));
    }

    @DeleteMapping("/faculty/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteFacultyMember(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        authService.deleteFacultyByAdmin(id, principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok("Faculty member deleted successfully", null));
    }

    @GetMapping("/transfer-admin/check-target")
    public ResponseEntity<ApiResponse<AdminTransferTargetCheckResponse>> checkTransferTarget(
            @RequestParam String email,
            @AuthenticationPrincipal UserPrincipal principal) {
        AdminTransferTargetCheckResponse res = authService.checkAdminTransferTarget(principal.getUser(), email);
        return ResponseEntity.ok(ApiResponse.ok(res));
    }

    @PostMapping("/transfer-admin/send-code")
    public ResponseEntity<ApiResponse<EmailVerificationService.SendCodeResult>> sendTransferCode(
            @AuthenticationPrincipal UserPrincipal principal) {
        EmailVerificationService.SendCodeResult result =
                emailVerificationService.sendAdminTransferCode(principal.getUser().getEmail(), principal.getUser().getFullName());
        String msg = result.mailDelivered()
                ? "A 6-digit verification code has been sent to your email."
                : result.smtpConfigured()
                        ? "Verification code generated, but SMTP email delivery failed — check network connection and backend console."
                        : "Verification code generated (SMTP not configured — check backend console).";
        return ResponseEntity.ok(ApiResponse.ok(msg, result));
    }

    @PostMapping("/transfer-admin/verify-code")
    public ResponseEntity<ApiResponse<Void>> verifyTransferCode(
            @Valid @RequestBody VerifyCodeRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        emailVerificationService.verifyAdminTransferCode(principal.getUser().getEmail(), request.getCode());
        return ResponseEntity.ok(ApiResponse.ok("Verification code confirmed", null));
    }

    @PostMapping("/transfer-admin")
    public ResponseEntity<ApiResponse<AuthResponse>> transferAdminRole(
            @Valid @RequestBody AdminTransferRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        AuthResponse updatedSession = authService.transferAdminRole(principal.getUser(), request);
        return ResponseEntity.ok(ApiResponse.ok(
                "Administrator role transferred successfully. Your account now holds Faculty Portal access.",
                updatedSession
        ));
    }
}

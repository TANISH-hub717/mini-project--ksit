package com.campus.booking.controller;

import com.campus.booking.dto.*;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.AuthService;
import com.campus.booking.service.EmailVerificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final EmailVerificationService emailVerificationService;

    public AuthController(AuthService authService, EmailVerificationService emailVerificationService) {
        this.authService = authService;
        this.emailVerificationService = emailVerificationService;
    }

    @PostMapping("/send-registration-code")
    public ResponseEntity<ApiResponse<EmailVerificationService.SendCodeResult>> sendRegistrationCode(
            @Valid @RequestBody SendVerificationCodeRequest request) {
        EmailVerificationService.SendCodeResult result =
                emailVerificationService.sendRegistrationCode(request.getEmail(), request.getFullName());
        String msg = result.mailDelivered()
                ? "A 6-digit verification code has been sent to your email."
                : "Verification code generated (SMTP not configured — check backend console).";
        return ResponseEntity.ok(ApiResponse.ok(msg, result));
    }

    @PostMapping("/verify-registration-code")
    public ResponseEntity<ApiResponse<Void>> verifyRegistrationCode(
            @Valid @RequestBody VerifyRegistrationCodeRequest request) {
        emailVerificationService.verifyCode(request.getEmail(), request.getCode());
        return ResponseEntity.ok(ApiResponse.ok("Email verified successfully", null));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        String msg = (response.getToken() == null)
                ? "Registration submitted! Your faculty account is awaiting administrator approval."
                : "Registration successful";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(msg, response));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok("Login successful", response));
    }

    @GetMapping("/system-status")
    public ResponseEntity<ApiResponse<SystemStatusResponse>> getSystemStatus() {
        SystemStatusResponse status = authService.getSystemStatus();
        return ResponseEntity.ok(ApiResponse.ok(status));
    }

    @PostMapping("/bootstrap-admin")
    public ResponseEntity<ApiResponse<AuthResponse>> bootstrapAdmin(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.bootstrapInitialAdmin(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Initial administrator created successfully", response));
    }

    @GetMapping("/profile")
    public ResponseEntity<ApiResponse<UserProfileResponse>> getProfile(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getUser() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Unauthenticated"));
        }
        UserProfileResponse profile = authService.getProfile(principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok(profile));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<UserProfileResponse>> updateProfile(
            @Valid @RequestBody UpdateProfileRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        UserProfileResponse updated = authService.updateProfile(principal.getUser(), request);
        return ResponseEntity.ok(ApiResponse.ok("Profile updated successfully", updated));
    }

    @PostMapping("/onboarding/send-code")
    public ResponseEntity<ApiResponse<EmailVerificationService.SendCodeResult>> sendOnboardingCode(
            @AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getUser() == null || !principal.isOnboarding()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Onboarding session is required"));
        }
        EmailVerificationService.SendCodeResult result =
                emailVerificationService.sendOnboardingPasswordCode(principal.getUser().getEmail(), principal.getUser().getFullName());
        String msg = result.mailDelivered()
                ? "A 6-digit verification code has been sent to your email."
                : "Verification code generated (SMTP not configured — check backend console).";
        return ResponseEntity.ok(ApiResponse.ok(msg, result));
    }

    @PostMapping("/onboarding/verify-code")
    public ResponseEntity<ApiResponse<Void>> verifyOnboardingCode(
            @Valid @RequestBody VerifyCodeRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getUser() == null || !principal.isOnboarding()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Onboarding session is required"));
        }
        emailVerificationService.verifyOnboardingPasswordCode(principal.getUser().getEmail(), request.getCode());
        return ResponseEntity.ok(ApiResponse.ok("Verification code confirmed", null));
    }

    @PutMapping("/onboarding/draft")
    public ResponseEntity<ApiResponse<UserProfileResponse>> saveOnboardingDraft(
            @Valid @RequestBody GoogleOnboardingDraftRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getUser() == null || !principal.isOnboarding()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Onboarding session is required"));
        }
        UserProfileResponse saved = authService.saveOnboardingDraft(principal.getUser(), request);
        return ResponseEntity.ok(ApiResponse.ok("Onboarding progress saved", saved));
    }

    @PostMapping("/complete-profile")
    public ResponseEntity<ApiResponse<AuthResponse>> completeGoogleProfile(
            @Valid @RequestBody CompleteGoogleProfileRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getUser() == null || !principal.isOnboarding()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Onboarding session is required"));
        }
        AuthResponse response = authService.completeGoogleOnboarding(principal.getUser(), request);
        return ResponseEntity.ok(ApiResponse.ok(
                "Profile completed! Your faculty account is awaiting administrator approval.",
                response
        ));
    }

    @PostMapping("/send-password-change-code")
    public ResponseEntity<ApiResponse<EmailVerificationService.SendCodeResult>> sendPasswordChangeCode(
            @AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getUser() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Unauthenticated"));
        }
        EmailVerificationService.SendCodeResult result =
                emailVerificationService.sendPasswordChangeCode(principal.getUser().getEmail(), principal.getUser().getFullName());
        String msg = result.mailDelivered()
                ? "A 6-digit verification code has been sent to your email."
                : "Verification code generated (SMTP not configured — check backend console).";
        return ResponseEntity.ok(ApiResponse.ok(msg, result));
    }

    @PostMapping("/verify-password-change-code")
    public ResponseEntity<ApiResponse<Void>> verifyPasswordChangeCode(
            @Valid @RequestBody VerifyCodeRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getUser() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Unauthenticated"));
        }
        emailVerificationService.verifyPasswordChangeCode(principal.getUser().getEmail(), request.getCode());
        return ResponseEntity.ok(ApiResponse.ok("Verification code confirmed", null));
    }

    @PutMapping("/change-password")
    public ResponseEntity<ApiResponse<UserProfileResponse>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        UserProfileResponse updated = authService.changePassword(principal.getUser(), request);
        return ResponseEntity.ok(ApiResponse.ok("Password updated successfully", updated));
    }

    @PostMapping("/firebase-sync")
    public ResponseEntity<ApiResponse<AuthResponse>> firebaseSync(@Valid @RequestBody FirebaseSyncRequest request) {
        AuthResponse response = authService.syncWithFirebase(request);
        String msg = (response.getToken() == null)
                ? "Account registered! Your faculty account is awaiting administrator approval."
                : "Firebase authentication synchronized";
        return ResponseEntity.ok(ApiResponse.ok(msg, response));
    }

    @DeleteMapping("/account")
    public ResponseEntity<ApiResponse<Void>> deleteAccount(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null || principal.getUser() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Unauthenticated"));
        }
        authService.deleteAccount(principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok("Your account has been closed and deleted successfully", null));
    }
}

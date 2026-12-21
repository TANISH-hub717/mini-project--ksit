package com.campus.booking.service;

import com.campus.booking.dto.*;
import com.campus.booking.entity.User;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.repository.VenueRepository;
import com.campus.booking.security.JwtService;
import com.campus.booking.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final VenueRepository venueRepository;
    private final BookingRepository bookingRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final FirebaseTokenService firebaseTokenService;
    private final EmailVerificationService emailVerificationService;
    private final NotificationService notificationService;

    @Value("${app.registration.verification.enabled:true}")
    private boolean registrationVerificationEnabled;

    @Value("${app.faculty.approval.required:true}")
    private boolean facultyApprovalRequired;

    @Value("${app.admin.bootstrap.enabled:false}")
    private boolean bootstrapEnabled;

    @Value("${app.admin.bootstrap.email:}")
    private String bootstrapEmail;

    @Value("${app.admin.bootstrap.password:}")
    private String bootstrapPassword;

    @Value("${app.admin.bootstrap.name:Campus Administrator}")
    private String bootstrapName;

    @Value("${app.admin.bootstrap.staff-id:ADM-001}")
    private String bootstrapStaffId;

    public AuthService(UserRepository userRepository,
                       VenueRepository venueRepository,
                       BookingRepository bookingRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       FirebaseTokenService firebaseTokenService,
                       EmailVerificationService emailVerificationService,
                       NotificationService notificationService) {
        this.userRepository = userRepository;
        this.venueRepository = venueRepository;
        this.bookingRepository = bookingRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.firebaseTokenService = firebaseTokenService;
        this.emailVerificationService = emailVerificationService;
        this.notificationService = notificationService;
    }

    @PostConstruct
    public void checkBootstrapAdmin() {
        if (bootstrapEnabled && bootstrapEmail != null && !bootstrapEmail.isBlank() &&
                bootstrapPassword != null && !bootstrapPassword.isBlank()) {
            if (!userRepository.existsByEmailIgnoreCase(bootstrapEmail.trim())) {
                User admin = new User(
                        bootstrapEmail.trim().toLowerCase(),
                        passwordEncoder.encode(bootstrapPassword.trim()),
                        bootstrapName.trim(),
                        bootstrapStaffId.trim(),
                        "Administration",
                        "System Administrator",
                        "",
                        "ROLE_ADMIN"
                );
                userRepository.save(admin);
            }
        }
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String cleanEmail = req.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmailIgnoreCase(cleanEmail)) {
            throw new BadRequestException("An account with this email address already exists");
        }

        String cleanStaffId = (req.getStaffId() != null && !req.getStaffId().trim().isBlank())
                ? req.getStaffId().trim()
                : null;

        if (cleanStaffId != null && userRepository.existsByStaffIdIgnoreCase(cleanStaffId)) {
            throw new BadRequestException("An account with this USN / Staff ID already exists");
        }

        validateRequiredPhone(req.getPhone());

        if (registrationVerificationEnabled) {
            emailVerificationService.verifyAndConsume(cleanEmail, req.getVerificationCode());
        }

        // If this is the very first user in an empty system, assign ROLE_ADMIN; otherwise ROLE_FACULTY
        long totalUsers = userRepository.count();
        String assignedRole = (totalUsers == 0) ? "ROLE_ADMIN" : "ROLE_FACULTY";

        User user = new User(
                cleanEmail,
                passwordEncoder.encode(req.getPassword()),
                req.getFullName().trim(),
                cleanStaffId,
                req.getDepartment() != null ? req.getDepartment().trim() : null,
                req.getDesignation() != null ? req.getDesignation().trim() : null,
                req.getPhone() != null ? req.getPhone().trim() : null,
                assignedRole
        );

        boolean requiresApproval = facultyApprovalRequired && "ROLE_FACULTY".equalsIgnoreCase(assignedRole);
        if (requiresApproval) {
            user.setIsActive(false);
            user.setApprovalStatus("PENDING_APPROVAL");
        } else {
            user.setIsActive(true);
            user.setApprovalStatus("APPROVED");
        }

        User saved = userRepository.save(user);
        if (requiresApproval) {
            notificationService.notifyAdminsOfFacultyRegistration(saved, "Email & Password");
            return new AuthResponse(null, UserProfileResponse.fromEntity(saved));
        }

        UserPrincipal principal = new UserPrincipal(saved);
        String token = jwtService.generateToken(principal);

        return new AuthResponse(token, UserProfileResponse.fromEntity(saved));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        String cleanEmail = req.getEmail().trim().toLowerCase();

        User user = userRepository.findByEmailIgnoreCase(cleanEmail)
                .orElseThrow(() -> new BadRequestException("Invalid email or password"));

        if (!passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Invalid email or password");
        }

        ensureAccountApprovedAndActive(user);

        UserPrincipal principal = new UserPrincipal(user);
        String token = jwtService.generateToken(principal);

        return new AuthResponse(token, UserProfileResponse.fromEntity(user));
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(User currentUser) {
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return UserProfileResponse.fromEntity(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(User currentUser, UpdateProfileRequest req) {
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String cleanStaffId = (req.getStaffId() != null && !req.getStaffId().trim().isBlank())
                ? req.getStaffId().trim()
                : null;

        if (cleanStaffId != null) {
            String currentStaffId = user.getStaffId();
            if ((currentStaffId == null || !currentStaffId.equalsIgnoreCase(cleanStaffId)) &&
                    userRepository.existsByStaffIdIgnoreCase(cleanStaffId)) {
                throw new BadRequestException("Another user already has this Staff ID / USN");
            }
        }

        validateRequiredPhone(req.getPhone());

        user.setFullName(req.getFullName().trim());
        user.setStaffId(cleanStaffId);
        user.setDepartment(req.getDepartment() != null ? req.getDepartment().trim() : null);
        user.setDesignation(req.getDesignation() != null ? req.getDesignation().trim() : null);
        user.setPhone(req.getPhone().trim());

        User updated = userRepository.save(user);
        return UserProfileResponse.fromEntity(updated);
    }

    @Transactional
    public AuthResponse syncWithFirebase(FirebaseSyncRequest req) {
        FirebaseTokenService.FirebaseUserData fbData = firebaseTokenService.verifyToken(req.getIdToken());
        if (!fbData.isEmailVerified()) {
            throw new BadRequestException("Firebase account email address is not verified");
        }
        if (fbData.getUid() == null || fbData.getUid().isBlank()) {
            throw new BadRequestException("Firebase token does not contain a valid subject");
        }

        String cleanEmail = fbData.getEmail().trim().toLowerCase();
        String firebaseUid = fbData.getUid().trim();

        User user = userRepository.findByFirebaseUid(firebaseUid).orElse(null);
        if (user == null) {
            user = userRepository.findByEmailIgnoreCase(cleanEmail).orElse(null);
            if (user != null) {
                if (user.getFirebaseUid() != null && !user.getFirebaseUid().isBlank()
                        && !user.getFirebaseUid().equals(firebaseUid)) {
                    throw new BadRequestException("Authentication failed: account identity mismatch");
                }
                if ("ROLE_ADMIN".equalsIgnoreCase(user.getRole())) {
                    throw new BadRequestException("Administrator accounts cannot be automatically linked via Firebase email matching. Please sign in with your administrator credentials.");
                }
                if (Boolean.TRUE.equals(user.getProfileCompleted()) || "REJECTED".equalsIgnoreCase(user.getApprovalStatus())) {
                    ensureAccountApprovedAndActive(user);
                }
                user.setFirebaseUid(firebaseUid);
                user = userRepository.save(user);
            }
        }

        if (user != null) {
            if ("REJECTED".equalsIgnoreCase(user.getApprovalStatus())) {
                throw new BadRequestException("Your faculty registration request was declined by the administrator.");
            }
            if (user.getEmail() != null && user.getEmail().endsWith("@campus.deleted")) {
                throw new BadRequestException("This account is currently deactivated. Please contact the administrator.");
            }

            if ("ROLE_FACULTY".equalsIgnoreCase(user.getRole()) && Boolean.FALSE.equals(user.getProfileCompleted())) {
                if ((user.getFullName() == null || user.getFullName().isBlank() || "Faculty Member".equals(user.getFullName()))
                        && fbData.getName() != null && !fbData.getName().isBlank()) {
                    user.setFullName(fbData.getName().trim());
                    user = userRepository.save(user);
                }
                UserPrincipal onboardingPrincipal = new UserPrincipal(user);
                String onboardingToken = jwtService.generateToken(onboardingPrincipal);
                return new AuthResponse(onboardingToken, UserProfileResponse.fromEntity(user));
            }

            ensureAccountApprovedAndActive(user);
            if ((user.getFullName() == null || user.getFullName().isBlank()) && fbData.getName() != null) {
                user.setFullName(fbData.getName());
                user = userRepository.save(user);
            }
        } else {
            // New user via Firebase Google or Email Auth
            // Role assignment rule: Google sign-in must not automatically grant administrator privileges.
            long totalUsers = userRepository.count();
            String assignedRole = (totalUsers == 0) ? "ROLE_ADMIN" : "ROLE_FACULTY";
            String displayName = (fbData.getName() != null && !fbData.getName().isBlank())
                    ? fbData.getName().trim()
                    : "Faculty Member";

            user = new User(
                    cleanEmail,
                    passwordEncoder.encode(java.util.UUID.randomUUID().toString()),
                    displayName,
                    null, // Staff ID is optional
                    null,
                    null,
                    null,
                    assignedRole
            );
            user.setFirebaseUid(firebaseUid);
            user.setPasswordConfigured(false);
            if ("ROLE_FACULTY".equalsIgnoreCase(assignedRole)) {
                // Keep onboarding incomplete and unapproved until mandatory profile + password are submitted.
                user.setProfileCompleted(false);
                user.setIsActive(false);
                user.setApprovalStatus("PENDING_APPROVAL");
            } else {
                user.setProfileCompleted(true);
                user.setIsActive(true);
                user.setApprovalStatus("APPROVED");
            }
            user = userRepository.save(user);
        }

        UserPrincipal principal = new UserPrincipal(user);
        String token = jwtService.generateToken(principal);
        return new AuthResponse(token, UserProfileResponse.fromEntity(user));
    }

    @Transactional
    public UserProfileResponse saveOnboardingDraft(User currentUser, GoogleOnboardingDraftRequest req) {
        User user = getIncompleteFacultyUserOrThrow(currentUser);

        if (req.getFullName() != null && !req.getFullName().trim().isBlank()) {
            user.setFullName(req.getFullName().trim());
        }
        if (req.getDepartment() != null) {
            user.setDepartment(req.getDepartment().trim().isBlank() ? null : req.getDepartment().trim());
        }
        if (req.getDesignation() != null) {
            user.setDesignation(req.getDesignation().trim().isBlank() ? null : req.getDesignation().trim());
        }
        if (req.getPhone() != null) {
            user.setPhone(req.getPhone().trim().isBlank() ? null : req.getPhone().trim());
        }
        if (req.getStaffId() != null) {
            String cleanStaffId = req.getStaffId().trim().isBlank() ? null : req.getStaffId().trim();
            if (cleanStaffId != null) {
                String existing = user.getStaffId();
                if ((existing == null || !existing.equalsIgnoreCase(cleanStaffId))
                        && userRepository.existsByStaffIdIgnoreCase(cleanStaffId)) {
                    throw new BadRequestException("Another user already has this Staff ID / Faculty ID");
                }
            }
            user.setStaffId(cleanStaffId);
        }

        User saved = userRepository.save(user);
        return UserProfileResponse.fromEntity(saved);
    }

    @Transactional
    public AuthResponse completeGoogleOnboarding(User currentUser, CompleteGoogleProfileRequest req) {
        User user = getIncompleteFacultyUserOrThrow(currentUser);

        validateRequiredPhone(req.getPhone());

        if (!req.getPassword().equals(req.getConfirmPassword())) {
            throw new BadRequestException("Passwords do not match");
        }

        String cleanStaffId = (req.getStaffId() != null && !req.getStaffId().trim().isBlank())
                ? req.getStaffId().trim()
                : null;
        if (cleanStaffId != null) {
            String existing = user.getStaffId();
            if ((existing == null || !existing.equalsIgnoreCase(cleanStaffId))
                    && userRepository.existsByStaffIdIgnoreCase(cleanStaffId)) {
                throw new BadRequestException("An account with this Faculty ID / Staff ID already exists");
            }
        }

        if (registrationVerificationEnabled) {
            emailVerificationService.verifyAndConsumeOnboardingPasswordCode(user.getEmail(), req.getVerificationCode());
        }

        user.setFullName(req.getFullName().trim());
        user.setDepartment(req.getDepartment().trim());
        user.setDesignation(req.getDesignation().trim());
        user.setPhone(req.getPhone().trim());
        user.setStaffId(cleanStaffId);
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setPasswordConfigured(true);
        user.setProfileCompleted(true);

        boolean requiresApproval = facultyApprovalRequired;
        if (requiresApproval) {
            user.setApprovalStatus("PENDING_APPROVAL");
            user.setIsActive(false);
        } else {
            user.setApprovalStatus("APPROVED");
            user.setIsActive(true);
        }

        User saved = userRepository.save(user);
        if (requiresApproval) {
            notificationService.notifyAdminsOfFacultyRegistration(saved, "Google Sign-In");
            return new AuthResponse(null, UserProfileResponse.fromEntity(saved));
        }

        UserPrincipal principal = new UserPrincipal(saved);
        String token = jwtService.generateToken(principal);
        return new AuthResponse(token, UserProfileResponse.fromEntity(saved));
    }

    private User getIncompleteFacultyUserOrThrow(User currentUser) {
        if (currentUser == null) {
            throw new BadRequestException("Authentication is required");
        }
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!"ROLE_FACULTY".equalsIgnoreCase(user.getRole())) {
            throw new BadRequestException("Only faculty accounts complete faculty onboarding.");
        }
        if ("REJECTED".equalsIgnoreCase(user.getApprovalStatus())) {
            throw new BadRequestException("Your faculty registration request was declined by the administrator.");
        }
        if (user.getEmail() != null && user.getEmail().endsWith("@campus.deleted")) {
            throw new BadRequestException("This account is currently deactivated.");
        }
        if (Boolean.TRUE.equals(user.getProfileCompleted())) {
            throw new BadRequestException("Faculty profile is already completed.");
        }
        return user;
    }

    @Transactional
    public void deleteAccount(User currentUser) {
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if ("ROLE_ADMIN".equalsIgnoreCase(user.getRole())) {
            long adminCount = userRepository.countByRole("ROLE_ADMIN");
            if (adminCount <= 1) {
                throw new BadRequestException("The primary administrator account cannot be deleted.");
            }
        }

        // Cancel all active bookings (PENDING or APPROVED)
        java.util.List<com.campus.booking.entity.Booking> userBookings =
                bookingRepository.findByUserIdOrderByEventDateDescStartTimeDesc(user.getId());

        for (com.campus.booking.entity.Booking b : userBookings) {
            if (b.getStatus() == com.campus.booking.entity.BookingStatus.PENDING ||
                b.getStatus() == com.campus.booking.entity.BookingStatus.APPROVED) {
                b.setStatus(com.campus.booking.entity.BookingStatus.CANCELLED);
                b.setRejectionReason("Account was closed and deleted by the user.");
                bookingRepository.save(b);
            }
        }

        // Retain historical audit references while deactivating the account and releasing email/UID
        user.setIsActive(false);
        user.setEmail("deleted_" + user.getId() + "_" + System.currentTimeMillis() + "@campus.deleted");
        user.setStaffId(null);
        user.setFirebaseUid(null);
        userRepository.save(user);
    }

    @Transactional
    public void deleteFacultyByAdmin(Long facultyId, User adminUser) {
        User target = userRepository.findById(facultyId)
                .orElseThrow(() -> new ResourceNotFoundException("Faculty member not found with ID: " + facultyId));

        if ("ROLE_ADMIN".equalsIgnoreCase(target.getRole())) {
            throw new BadRequestException("Administrator accounts cannot be deleted via faculty management.");
        }
        if (adminUser != null && target.getId().equals(adminUser.getId())) {
            throw new BadRequestException("You cannot delete your own account.");
        }
        if (!Boolean.TRUE.equals(target.getIsActive()) && target.getEmail() != null && target.getEmail().endsWith("@campus.deleted")) {
            throw new ResourceNotFoundException("Faculty member has already been deleted.");
        }

        java.util.List<com.campus.booking.entity.Booking> userBookings =
                bookingRepository.findByUserIdOrderByEventDateDescStartTimeDesc(target.getId());

        for (com.campus.booking.entity.Booking b : userBookings) {
            if (b.getStatus() == com.campus.booking.entity.BookingStatus.PENDING ||
                b.getStatus() == com.campus.booking.entity.BookingStatus.APPROVED) {
                b.setStatus(com.campus.booking.entity.BookingStatus.CANCELLED);
                b.setRejectionReason("Faculty account was deleted by administrator.");
                bookingRepository.save(b);
            }
        }

        target.setIsActive(false);
        target.setEmail("deleted_" + target.getId() + "_" + System.currentTimeMillis() + "@campus.deleted");
        target.setStaffId(null);
        target.setFirebaseUid(null);
        userRepository.save(target);
    }

    @Transactional
    public FacultyResponse approveFacultyByAdmin(Long facultyId, User adminUser) {
        User target = userRepository.findById(facultyId)
                .orElseThrow(() -> new ResourceNotFoundException("Faculty member not found with ID: " + facultyId));

        if ("ROLE_ADMIN".equalsIgnoreCase(target.getRole())) {
            throw new BadRequestException("Administrator accounts do not require faculty approval.");
        }
        if (target.getEmail() != null && target.getEmail().endsWith("@campus.deleted")) {
            throw new ResourceNotFoundException("Faculty member has been deleted.");
        }
        if (Boolean.FALSE.equals(target.getProfileCompleted())) {
            throw new BadRequestException("Cannot approve faculty member before they complete their mandatory onboarding profile.");
        }

        boolean wasAlreadyApproved = "APPROVED".equalsIgnoreCase(target.getApprovalStatus())
                && Boolean.TRUE.equals(target.getIsActive());

        target.setIsActive(true);
        target.setApprovalStatus("APPROVED");
        User saved = userRepository.save(target);

        if (!wasAlreadyApproved) {
            notificationService.notifyFacultyOfAccountDecision(saved, true, null);
        }

        long totalBookings = bookingRepository.findByUserIdOrderByEventDateDescStartTimeDesc(saved.getId()).size();
        return FacultyResponse.fromEntity(saved, totalBookings);
    }

    @Transactional
    public FacultyResponse rejectFacultyByAdmin(Long facultyId, String reason, User adminUser) {
        User target = userRepository.findById(facultyId)
                .orElseThrow(() -> new ResourceNotFoundException("Faculty member not found with ID: " + facultyId));

        if ("ROLE_ADMIN".equalsIgnoreCase(target.getRole())) {
            throw new BadRequestException("Administrator accounts cannot be rejected via faculty management.");
        }
        if (target.getEmail() != null && target.getEmail().endsWith("@campus.deleted")) {
            throw new ResourceNotFoundException("Faculty member has been deleted.");
        }

        target.setIsActive(false);
        target.setApprovalStatus("REJECTED");
        User saved = userRepository.save(target);

        notificationService.notifyFacultyOfAccountDecision(saved, false, reason);

        long totalBookings = bookingRepository.findByUserIdOrderByEventDateDescStartTimeDesc(saved.getId()).size();
        return FacultyResponse.fromEntity(saved, totalBookings);
    }

    private void ensureAccountApprovedAndActive(User user) {
        if ("PENDING_APPROVAL".equalsIgnoreCase(user.getApprovalStatus())) {
            throw new BadRequestException("Your faculty account is pending administrator approval. You will receive an email once approved.");
        }
        if ("REJECTED".equalsIgnoreCase(user.getApprovalStatus())) {
            throw new BadRequestException("Your faculty registration request was declined by the administrator.");
        }
        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new BadRequestException("This account is currently deactivated. Please contact the administrator.");
        }
    }

    @Transactional
    public UserProfileResponse changePassword(User currentUser, ChangePasswordRequest req) {
        User user = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (Boolean.TRUE.equals(user.getPasswordConfigured())) {
            if (req.getCurrentPassword() == null || req.getCurrentPassword().isBlank()) {
                throw new BadRequestException("Current password is required");
            }
            if (!passwordEncoder.matches(req.getCurrentPassword(), user.getPasswordHash())) {
                throw new BadRequestException("Incorrect current password");
            }
        }

        if (registrationVerificationEnabled) {
            emailVerificationService.verifyAndConsumePasswordChangeCode(user.getEmail(), req.getVerificationCode());
        }

        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        user.setPasswordConfigured(true);
        User saved = userRepository.save(user);
        return UserProfileResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public SystemStatusResponse getSystemStatus() {
        long admins = userRepository.countByRole("ROLE_ADMIN");
        long users = userRepository.count();
        long venues = venueRepository.count();
        long bookings = bookingRepository.count();
        return new SystemStatusResponse(admins > 0, users, venues, bookings);
    }

    @Transactional
    public AuthResponse bootstrapInitialAdmin(RegisterRequest req) {
        long admins = userRepository.countByRole("ROLE_ADMIN");
        if (admins > 0) {
            throw new BadRequestException("An administrator already exists. Please login with your administrator credentials.");
        }

        String cleanEmail = req.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(cleanEmail)) {
            throw new BadRequestException("Email already in use");
        }

        validateRequiredPhone(req.getPhone());

        if (registrationVerificationEnabled) {
            emailVerificationService.verifyAndConsume(cleanEmail, req.getVerificationCode());
        }

        String cleanStaffId = (req.getStaffId() != null && !req.getStaffId().trim().isBlank())
                ? req.getStaffId().trim()
                : null;

        User admin = new User(
                cleanEmail,
                passwordEncoder.encode(req.getPassword()),
                req.getFullName().trim(),
                cleanStaffId,
                "Administration",
                "System Administrator",
                req.getPhone() != null ? req.getPhone().trim() : null,
                "ROLE_ADMIN"
        );

        User saved = userRepository.save(admin);
        UserPrincipal principal = new UserPrincipal(saved);
        String token = jwtService.generateToken(principal);

        return new AuthResponse(token, UserProfileResponse.fromEntity(saved));
    }

    @Transactional(readOnly = true)
    public AdminTransferTargetCheckResponse checkAdminTransferTarget(User currentUser, String rawTargetEmail) {
        User currentAdmin = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Administrator account not found"));
        if (!"ROLE_ADMIN".equalsIgnoreCase(currentAdmin.getRole()) || !Boolean.TRUE.equals(currentAdmin.getIsActive())) {
            throw new BadRequestException("Only active administrators can perform role transfers.");
        }

        if (rawTargetEmail == null || rawTargetEmail.trim().isBlank() || !rawTargetEmail.contains("@")) {
            throw new BadRequestException("Please enter a valid target email address.");
        }
        String cleanEmail = rawTargetEmail.trim().toLowerCase();

        if (cleanEmail.equalsIgnoreCase(currentAdmin.getEmail())) {
            return new AdminTransferTargetCheckResponse(
                    true,
                    false,
                    currentAdmin.getFullName(),
                    currentAdmin.getRole(),
                    currentAdmin.getApprovalStatus(),
                    "You already hold the System Administrator role for this email address."
            );
        }

        User target = userRepository.findByEmailIgnoreCase(cleanEmail).orElse(null);
        if (target == null) {
            return new AdminTransferTargetCheckResponse(
                    false,
                    true,
                    null,
                    null,
                    null,
                    "No existing account found for this email. Submitting will create a new System Administrator account."
            );
        }

        String eligibilityError = validateExistingTransferTarget(target);
        if (eligibilityError != null) {
            return new AdminTransferTargetCheckResponse(
                    true,
                    false,
                    target.getFullName(),
                    target.getRole(),
                    target.getApprovalStatus(),
                    eligibilityError
            );
        }

        return new AdminTransferTargetCheckResponse(
                true,
                true,
                target.getFullName(),
                target.getRole(),
                target.getApprovalStatus(),
                "Existing account found (" + target.getFullName() + "). Submitting will promote this user to System Administrator."
        );
    }

    @Transactional
    public AuthResponse transferAdminRole(User currentUser, AdminTransferRequest req) {
        User currentAdmin = userRepository.findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Administrator account not found"));

        if (!"ROLE_ADMIN".equalsIgnoreCase(currentAdmin.getRole()) || !Boolean.TRUE.equals(currentAdmin.getIsActive())) {
            throw new BadRequestException("Only active administrators can transfer the administrator role.");
        }

        if (Boolean.TRUE.equals(currentAdmin.getPasswordConfigured())) {
            if (req.getCurrentPassword() == null || req.getCurrentPassword().isBlank()
                    || !passwordEncoder.matches(req.getCurrentPassword(), currentAdmin.getPasswordHash())) {
                throw new BadRequestException("Incorrect current administrator password.");
            }
        }

        if (registrationVerificationEnabled) {
            emailVerificationService.verifyAndConsumeAdminTransferCode(currentAdmin.getEmail(), req.getVerificationCode());
        }

        String cleanTargetEmail = req.getTargetEmail() != null ? req.getTargetEmail().trim().toLowerCase() : "";
        if (cleanTargetEmail.isBlank()) {
            throw new BadRequestException("Target administrator email address is required.");
        }
        if (cleanTargetEmail.equalsIgnoreCase(currentAdmin.getEmail())) {
            throw new BadRequestException("You cannot transfer the administrator role to your own account.");
        }

        User existingTarget = userRepository.findByEmailIgnoreCase(cleanTargetEmail).orElse(null);
        User savedNewAdmin;
        boolean createdNewAccount;

        if (existingTarget != null) {
            String eligibilityError = validateExistingTransferTarget(existingTarget);
            if (eligibilityError != null) {
                throw new BadRequestException(eligibilityError);
            }
            existingTarget.setRole("ROLE_ADMIN");
            existingTarget.setIsActive(true);
            existingTarget.setApprovalStatus("APPROVED");
            existingTarget.setProfileCompleted(true);
            savedNewAdmin = userRepository.save(existingTarget);
            createdNewAccount = false;
        } else {
            String cleanName = req.getTargetFullName() != null ? req.getTargetFullName().trim() : "";
            if (cleanName.isBlank()) {
                throw new BadRequestException("Full name is required when creating a new administrator account.");
            }
            validateRequiredPhone(req.getTargetPhone());

            String rawNewPassword = req.getNewAdminPassword();
            if (rawNewPassword == null || rawNewPassword.isBlank()) {
                throw new BadRequestException("An initial temporary password is required when creating a new administrator account.");
            }
            if (!com.campus.booking.validation.PasswordPolicyValidator.matchesPolicy(rawNewPassword)) {
                throw new BadRequestException("Initial password must be at least 8 characters with uppercase, lowercase, and a number.");
            }

            User newAdmin = new User(
                    cleanTargetEmail,
                    passwordEncoder.encode(rawNewPassword),
                    cleanName,
                    null,
                    "Administration",
                    "System Administrator",
                    req.getTargetPhone().trim(),
                    "ROLE_ADMIN"
            );
            newAdmin.setIsActive(true);
            newAdmin.setApprovalStatus("APPROVED");
            newAdmin.setProfileCompleted(true);
            newAdmin.setPasswordConfigured(true);
            savedNewAdmin = userRepository.save(newAdmin);
            createdNewAccount = true;
        }

        currentAdmin.setRole("ROLE_FACULTY");
        currentAdmin.setIsActive(true);
        currentAdmin.setApprovalStatus("APPROVED");
        currentAdmin.setProfileCompleted(true);
        User savedFormerAdmin = userRepository.save(currentAdmin);

        notificationService.notifyAdminRoleTransfer(savedFormerAdmin, savedNewAdmin, createdNewAccount);

        String newToken = jwtService.generateToken(new UserPrincipal(savedFormerAdmin));
        return new AuthResponse(newToken, UserProfileResponse.fromEntity(savedFormerAdmin));
    }

    private String validateExistingTransferTarget(User target) {
        if (target.getEmail() != null && target.getEmail().endsWith("@campus.deleted")) {
            return "Cannot transfer administrator role to a deleted account.";
        }
        if ("ROLE_ADMIN".equalsIgnoreCase(target.getRole())) {
            return "This user already holds the System Administrator role.";
        }
        if ("REJECTED".equalsIgnoreCase(target.getApprovalStatus())) {
            return "Cannot transfer the administrator role to a declined account.";
        }
        if (!Boolean.TRUE.equals(target.getProfileCompleted())) {
            return "Target user must complete faculty onboarding before receiving administrator privileges.";
        }
        if (!Boolean.TRUE.equals(target.getIsActive()) && !"PENDING_APPROVAL".equalsIgnoreCase(target.getApprovalStatus())) {
            return "Cannot transfer the administrator role to a deactivated account.";
        }
        return null;
    }

    private void validateRequiredPhone(String phone) {
        if (phone == null || phone.trim().isBlank()) {
            throw new BadRequestException("Contact phone number is required");
        }
        String phoneDigits = phone.replaceAll("\\D", "");
        if (phoneDigits.length() < 10) {
            throw new BadRequestException("Please enter a valid 10-digit mobile number");
        }
    }
}

package com.campus.booking;

import com.campus.booking.entity.User;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.security.JwtService;
import com.campus.booking.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.registration.verification.enabled=false")
@Transactional
@SuppressWarnings("null")
class GoogleOnboardingSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User onboardingUser;
    private User pendingCompletedUser;
    private User approvedFacultyUser;
    private User adminUser;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        userRepository.deleteAll();

        adminUser = new User("admin.onb@ksit.edu.in", passwordEncoder.encode("Admin@1234"),
                "Admin Onb", "ADM-ONB", "Administration", "Admin", "9999999990", "ROLE_ADMIN");
        adminUser.setProfileCompleted(true);
        adminUser.setApprovalStatus("APPROVED");
        adminUser.setIsActive(true);
        adminUser = userRepository.save(adminUser);

        onboardingUser = new User("incomplete.google@ksit.edu.in", passwordEncoder.encode("Rand@1234"),
                "Incomplete Google", null, null, null, null, "ROLE_FACULTY");
        onboardingUser.setFirebaseUid("fb-incomplete-1");
        onboardingUser.setPasswordConfigured(false);
        onboardingUser.setProfileCompleted(false);
        onboardingUser.setApprovalStatus("PENDING_APPROVAL");
        onboardingUser.setIsActive(false);
        onboardingUser = userRepository.save(onboardingUser);

        pendingCompletedUser = new User("pending.google@ksit.edu.in", passwordEncoder.encode("Fac@12345"),
                "Pending Faculty", null, "CSE", "Professor", "9876543211", "ROLE_FACULTY");
        pendingCompletedUser.setFirebaseUid("fb-pending-1");
        pendingCompletedUser.setPasswordConfigured(true);
        pendingCompletedUser.setProfileCompleted(true);
        pendingCompletedUser.setApprovalStatus("PENDING_APPROVAL");
        pendingCompletedUser.setIsActive(false);
        pendingCompletedUser = userRepository.save(pendingCompletedUser);

        approvedFacultyUser = new User("approved.google@ksit.edu.in", passwordEncoder.encode("Fac@12345"),
                "Approved Faculty", "FAC-APP", "CSE", "Professor", "9876543212", "ROLE_FACULTY");
        approvedFacultyUser.setFirebaseUid("fb-approved-1");
        approvedFacultyUser.setPasswordConfigured(true);
        approvedFacultyUser.setProfileCompleted(true);
        approvedFacultyUser.setApprovalStatus("APPROVED");
        approvedFacultyUser.setIsActive(true);
        approvedFacultyUser = userRepository.save(approvedFacultyUser);
    }

    @Test
    @DisplayName("Incomplete onboarding JWT can access /profile GET and onboarding endpoints, but is blocked (403) from protected faculty & admin APIs")
    void incompleteProfileCannotBypassToProtectedApis() throws Exception {
        String onboardingToken = jwtService.generateToken(new UserPrincipal(onboardingUser));

        // Allowed for onboarding UI resume & completion
        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + onboardingToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profileCompleted").value(false));

        mockMvc.perform(put("/api/auth/onboarding/draft")
                        .header("Authorization", "Bearer " + onboardingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Updated Google Name\",\"phone\":\"9876543210\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Updated Google Name"));

        // Blocked from faculty bookings, notifications, profile updates, and admin routes
        mockMvc.perform(get("/api/bookings/my")
                        .header("Authorization", "Bearer " + onboardingToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + onboardingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + onboardingToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/auth/profile")
                        .header("Authorization", "Bearer " + onboardingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Bypass\",\"phone\":\"9876543210\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/faculty")
                        .header("Authorization", "Bearer " + onboardingToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Completing onboarding validates missing fields and converts account to PENDING_APPROVAL blocking further JWT reuse")
    void completeProfileValidationAndPostSubmissionLockout() throws Exception {
        String onboardingToken = jwtService.generateToken(new UserPrincipal(onboardingUser));

        // Missing department & designation -> 400 Bad Request
        mockMvc.perform(post("/api/auth/complete-profile")
                        .header("Authorization", "Bearer " + onboardingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Prof. Google\",\"phone\":\"9876543210\",\"password\":\"Faculty@123\",\"confirmPassword\":\"Faculty@123\"}"))
                .andExpect(status().isBadRequest());

        // Missing contact number -> 400 Bad Request
        mockMvc.perform(post("/api/auth/complete-profile")
                        .header("Authorization", "Bearer " + onboardingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Prof. Google\",\"department\":\"CSE\",\"designation\":\"Associate Professor\",\"password\":\"Faculty@123\",\"confirmPassword\":\"Faculty@123\"}"))
                .andExpect(status().isBadRequest());

        // Contact number under 10 digits -> 400 Bad Request
        mockMvc.perform(post("/api/auth/complete-profile")
                        .header("Authorization", "Bearer " + onboardingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Prof. Google\",\"department\":\"CSE\",\"designation\":\"Associate Professor\",\"phone\":\"123456789\",\"password\":\"Faculty@123\",\"confirmPassword\":\"Faculty@123\"}"))
                .andExpect(status().isBadRequest());

        // Complete valid submission succeeds, saves contact number, and yields null token
        mockMvc.perform(post("/api/auth/complete-profile")
                        .header("Authorization", "Bearer " + onboardingToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Prof. Google\",\"department\":\"CSE\",\"designation\":\"Associate Professor\",\"phone\":\"9876543210\",\"password\":\"Faculty@123\",\"confirmPassword\":\"Faculty@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isEmpty())
                .andExpect(jsonPath("$.data.user.phone").value("9876543210"))
                .andExpect(jsonPath("$.data.user.profileCompleted").value(true))
                .andExpect(jsonPath("$.data.user.approvalStatus").value("PENDING_APPROVAL"));

        // Replaying the same onboarding JWT must now fail with 401 Unauthorized
        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", "Bearer " + onboardingToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/bookings/my")
                        .header("Authorization", "Bearer " + onboardingToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Pending completed user cannot access protected APIs, while approved faculty and admin operate normally")
    void pendingBlockedWhileApprovedAndAdminAllowed() throws Exception {
        String pendingToken = jwtService.generateToken(new UserPrincipal(pendingCompletedUser));
        mockMvc.perform(get("/api/bookings/my")
                        .header("Authorization", "Bearer " + pendingToken))
                .andExpect(status().isUnauthorized());

        String approvedToken = jwtService.generateToken(new UserPrincipal(approvedFacultyUser));
        mockMvc.perform(get("/api/bookings/my")
                        .header("Authorization", "Bearer " + approvedToken))
                .andExpect(status().isOk());

        // Approved faculty cannot call onboarding-only endpoints
        mockMvc.perform(post("/api/auth/onboarding/send-code")
                        .header("Authorization", "Bearer " + approvedToken))
                .andExpect(status().isForbidden());

        String adminToken = jwtService.generateToken(new UserPrincipal(adminUser));
        mockMvc.perform(get("/api/admin/faculty")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }
}

package com.campus.booking;

import com.campus.booking.entity.*;
import com.campus.booking.repository.*;
import com.campus.booking.security.JwtService;
import com.campus.booking.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@SuppressWarnings("null")
public class CalendarPrivacyAndOwnershipTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private VenueRepository venueRepository;
    @Autowired private DepartmentCellRepository departmentCellRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private User faculty1;
    private User faculty2;
    private User admin;
    private Venue venue;
    private DepartmentCell dept;

    private String faculty1Token;
    private String faculty2Token;
    private String adminToken;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAllInBatch();
        venueRepository.deleteAllInBatch();
        departmentCellRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();

        admin = userRepository.save(new User(
                "admin-cal@ksit.edu.in", passwordEncoder.encode("Admin@123"),
                "Calendar Admin", "ADM-CAL", "Administration", "Administrator", "+91 9000000010", "ROLE_ADMIN"
        ));
        faculty1 = userRepository.save(new User(
                "fac1-cal@ksit.edu.in", passwordEncoder.encode("Faculty@123"),
                "Dr. Meera Iyer", "FAC-CAL-1", "CSE", "Professor", "+91 9000000011", "ROLE_FACULTY"
        ));
        faculty2 = userRepository.save(new User(
                "fac2-cal@ksit.edu.in", passwordEncoder.encode("Faculty@123"),
                "Prof. Vikram Joshi", "FAC-CAL-2", "ECE", "Assistant Professor", "+91 9000000012", "ROLE_FACULTY"
        ));
        dept = departmentCellRepository.save(new DepartmentCell(
                "CSE Department", DepartmentType.DEPARTMENT, "CSE", admin
        ));
        venue = venueRepository.save(new Venue(
                "KSIT Auditorium", VenueType.AUDITORIUM, "Main Block", "Ground", "A-101",
                250, "Main Hall", "Projector", "Standard"
        ));

        faculty1Token = jwtService.generateToken(new UserPrincipal(faculty1));
        faculty2Token = jwtService.generateToken(new UserPrincipal(faculty2));
        adminToken = jwtService.generateToken(new UserPrincipal(admin));
    }

    private Booking createBooking(User owner, BookingStatus status, String title, LocalDate date) {
        Booking b = new Booking(
                "CRB-CAL-" + System.nanoTime() % 100000,
                venue, owner, dept, title, "Department Event",
                date, LocalTime.of(10, 0), LocalTime.of(12, 0), 60, "Mic", "Stage", "Private remarks"
        );
        b.setStatus(status);
        if (status == BookingStatus.APPROVED) {
            b.setApprovedBy(admin);
        } else if (status == BookingStatus.REJECTED) {
            b.setRejectionReason("Internal maintenance");
        }
        return bookingRepository.save(b);
    }

    @Test
    @DisplayName("Public calendar visitor does not receive organiser email, staffId, phone, or internal remarks")
    void publicCalendarRedactsOrganiserPii() throws Exception {
        LocalDate date = LocalDate.now().plusDays(5);
        createBooking(faculty1, BookingStatus.APPROVED, "Public Tech Talk", date);

        mockMvc.perform(get("/api/bookings/calendar")
                        .param("fromDate", date.minusDays(1).toString())
                        .param("toDate", date.plusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Public Tech Talk"))
                .andExpect(jsonPath("$.data[0].userFullName").value("Dr. Meera Iyer"))
                .andExpect(jsonPath("$.data[0].userId").value(nullValue()))
                .andExpect(jsonPath("$.data[0].userEmail").value(nullValue()))
                .andExpect(jsonPath("$.data[0].userStaffId").value(nullValue()))
                .andExpect(jsonPath("$.data[0].userPhone").value(nullValue()))
                .andExpect(jsonPath("$.data[0].additionalRemarks").value(nullValue()));
    }

    @Test
    @DisplayName("Authenticated faculty sees own PII only; admin sees all organiser PII")
    void authenticatedCalendarRespectsPermissions() throws Exception {
        LocalDate date1 = LocalDate.now().plusDays(5);
        LocalDate date2 = LocalDate.now().plusDays(6);
        createBooking(faculty1, BookingStatus.APPROVED, "Faculty1 Event", date1);
        createBooking(faculty2, BookingStatus.APPROVED, "Faculty2 Event", date2);

        // Faculty1 sees own email/staffId, not Faculty2's
        mockMvc.perform(get("/api/bookings/calendar")
                        .header("Authorization", "Bearer " + faculty1Token)
                        .param("fromDate", date1.minusDays(1).toString())
                        .param("toDate", date2.plusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Faculty1 Event"))
                .andExpect(jsonPath("$.data[0].userEmail").value("fac1-cal@ksit.edu.in"))
                .andExpect(jsonPath("$.data[0].userStaffId").value("FAC-CAL-1"))
                .andExpect(jsonPath("$.data[1].title").value("Faculty2 Event"))
                .andExpect(jsonPath("$.data[1].userEmail").value(nullValue()))
                .andExpect(jsonPath("$.data[1].userStaffId").value(nullValue()));

        // Admin sees both
        mockMvc.perform(get("/api/bookings/calendar")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("fromDate", date1.minusDays(1).toString())
                        .param("toDate", date2.plusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].userEmail").value("fac1-cal@ksit.edu.in"))
                .andExpect(jsonPath("$.data[1].userEmail").value("fac2-cal@ksit.edu.in"));
    }

    @Test
    @DisplayName("Booking access and cancellation enforce unauthenticated 401, non-owner 403, pending cancel 200, and approved direct-cancel 400")
    void bookingOwnershipAndCancellationRules() throws Exception {
        Booking pending = createBooking(faculty1, BookingStatus.PENDING, "Pending Talk", LocalDate.now().plusDays(4));
        Booking approved = createBooking(faculty1, BookingStatus.APPROVED, "Approved Talk", LocalDate.now().plusDays(7));

        // Unauthenticated
        mockMvc.perform(get("/api/bookings/" + pending.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/bookings/" + pending.getId() + "/cancel")).andExpect(status().isUnauthorized());

        // Non-owner faculty2
        mockMvc.perform(get("/api/bookings/" + pending.getId())
                        .header("Authorization", "Bearer " + faculty2Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/bookings/" + pending.getId() + "/cancel")
                        .header("Authorization", "Bearer " + faculty2Token))
                .andExpect(status().isForbidden());

        // Owner views own booking
        mockMvc.perform(get("/api/bookings/" + pending.getId())
                        .header("Authorization", "Bearer " + faculty1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Pending Talk"));

        // Owner cancels pending booking directly -> 200
        mockMvc.perform(put("/api/bookings/" + pending.getId() + "/cancel")
                        .header("Authorization", "Bearer " + faculty1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        // Owner cannot direct-cancel approved booking -> 400 (must use cancellation request)
        mockMvc.perform(put("/api/bookings/" + approved.getId() + "/cancel")
                        .header("Authorization", "Bearer " + faculty1Token))
                .andExpect(status().isBadRequest());

        // Admin can access and cancel approved booking -> 200
        mockMvc.perform(get("/api/bookings/" + approved.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/bookings/" + approved.getId() + "/cancel")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }
}

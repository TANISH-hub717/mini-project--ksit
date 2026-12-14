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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@SuppressWarnings("null")
public class AdminFacultyDeleteTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private DepartmentCellRepository departmentRepository;
    @Autowired private VenueRepository venueRepository;
    @Autowired private BookingRepository bookingRepository;

    private User admin;
    private User faculty;
    private String adminJwt;
    private String facultyJwt;
    private Booking facultyBooking;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAllInBatch();
        venueRepository.deleteAllInBatch();
        departmentRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();

        admin = userRepository.save(new User(
                "admin-del@ksit.edu.in", "encoded", "Admin User", "ADM-99",
                "Administration", "Admin", "9000000001", "ROLE_ADMIN"
        ));
        faculty = userRepository.save(new User(
                "faculty-del@ksit.edu.in", "encoded", "Faculty To Delete", "FAC-99",
                "CSE", "Assistant Professor", "9000000002", "ROLE_FACULTY"
        ));
        faculty.setFirebaseUid("fb-uid-99");
        faculty = userRepository.save(faculty);

        adminJwt = "Bearer " + jwtService.generateToken(new UserPrincipal(admin));
        facultyJwt = "Bearer " + jwtService.generateToken(new UserPrincipal(faculty));

        DepartmentCell dept = departmentRepository.save(new DepartmentCell("CSE", DepartmentType.DEPARTMENT, "CSE", admin));
        Venue venue = venueRepository.save(new Venue("Test Hall", VenueType.SEMINAR_HALL, "Main", "1", "101", 100, "Desc", "Proj", "Instr"));

        facultyBooking = new Booking();
        facultyBooking.setBookingReference("KSIT-201226-SEM-0099");
        facultyBooking.setVenue(venue);
        facultyBooking.setUser(faculty);
        facultyBooking.setDepartmentCell(dept);
        facultyBooking.setTitle("Faculty Seminar");
        facultyBooking.setEventDate(LocalDate.now().plusDays(10));
        facultyBooking.setStartTime(LocalTime.of(10, 0));
        facultyBooking.setEndTime(LocalTime.of(12, 0));
        facultyBooking.setWholeDay(false);
        facultyBooking.setAttendees(50);
        facultyBooking.setStatus(BookingStatus.APPROVED);
        facultyBooking = bookingRepository.save(facultyBooking);
    }

    @Test
    @DisplayName("Admin can delete faculty member: cancels active bookings, revokes JWT, hides from directory, and protects admin accounts")
    void adminDeleteFacultyLifecycle() throws Exception {
        // Non-admin cannot delete faculty
        mockMvc.perform(delete("/api/admin/faculty/{id}", faculty.getId())
                        .header("Authorization", facultyJwt))
                .andExpect(status().isForbidden());

        // Admin cannot delete an admin account via faculty delete endpoint
        mockMvc.perform(delete("/api/admin/faculty/{id}", admin.getId())
                        .header("Authorization", adminJwt))
                .andExpect(status().isBadRequest());

        // Admin deletes faculty member
        mockMvc.perform(delete("/api/admin/faculty/{id}", faculty.getId())
                        .header("Authorization", adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Faculty disappears from /api/admin/faculty listing
        mockMvc.perform(get("/api/admin/faculty")
                        .header("Authorization", adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        // Faculty's existing JWT is now rejected
        mockMvc.perform(get("/api/auth/profile")
                        .header("Authorization", facultyJwt))
                .andExpect(status().isUnauthorized());

        // Faculty's active booking is cancelled while historical record remains intact
        Booking updatedBooking = bookingRepository.findById(facultyBooking.getId()).orElseThrow();
        assertEquals(BookingStatus.CANCELLED, updatedBooking.getStatus());

        User deletedUser = userRepository.findById(faculty.getId()).orElseThrow();
        assertFalse(deletedUser.getIsActive());
        assertNull(deletedUser.getFirebaseUid());
        assertTrue(deletedUser.getEmail().endsWith("@campus.deleted"));
    }
}

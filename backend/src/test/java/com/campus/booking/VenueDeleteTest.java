package com.campus.booking;

import com.campus.booking.dto.BookingResponse;
import com.campus.booking.entity.*;
import com.campus.booking.repository.*;
import com.campus.booking.security.JwtService;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.BookingService;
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
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class VenueDeleteTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private VenueRepository venueRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private DepartmentCellRepository departmentCellRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private EventChangeRequestRepository changeRequestRepository;
    @Autowired private VenueMediaRepository venueMediaRepository;
    @Autowired private BookingService bookingService;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void adminDeleteVenue_removesVenueWithBookingsAndPreservesHistorySnapshots() throws Exception {
        User admin = saveUser("admin.vdel@ksit.edu.in", "ROLE_ADMIN");
        User faculty = saveUser("fac.vdel@ksit.edu.in", "ROLE_FACULTY");
        String adminToken = jwtService.generateToken(new UserPrincipal(admin));

        DepartmentCell dept = departmentCellRepository.save(
                new DepartmentCell("CSE VDel", DepartmentType.DEPARTMENT, "CSE", admin));

        Venue venue = venueRepository.save(new Venue(
                "Deletable Auditorium",
                VenueType.AUDITORIUM,
                "New Block",
                "Ground Floor",
                "A-105",
                300,
                "Test venue",
                "Projector",
                null
        ));

        VenueMedia media = new VenueMedia();
        media.setVenue(venue);
        media.setMediaType(VenueMediaType.IMAGE);
        media.setSourceType(VenueMediaSourceType.URL);
        media.setMediaUrl("https://example.com/hall.jpg");
        media.setIsPrimary(true);
        venueMediaRepository.save(media);

        Booking booking = new Booking(
                "KSIT-VDEL-0001",
                venue,
                faculty,
                dept,
                "Annual Convocation",
                "Academic event",
                LocalDate.now().plusDays(10),
                LocalTime.of(10, 0),
                LocalTime.of(12, 0),
                120,
                null,
                null,
                null
        );
        booking.setStatus(BookingStatus.APPROVED);
        booking = bookingRepository.save(booking);

        EventChangeRequest cr = new EventChangeRequest();
        cr.setBooking(booking);
        cr.setRequestedBy(faculty);
        cr.setRequestType(ChangeRequestType.POSTPONEMENT);
        cr.setStatus(ChangeRequestStatus.PENDING);
        cr.setCurrentVenue(venue);
        cr.setCurrentEventDate(booking.getEventDate());
        cr.setCurrentStartTime(booking.getStartTime());
        cr.setCurrentEndTime(booking.getEndTime());
        cr.setCurrentAttendees(booking.getAttendees());
        cr.setProposedVenue(venue);
        cr.setProposedEventDate(LocalDate.now().plusDays(12));
        cr.setProposedStartTime(LocalTime.of(10, 0));
        cr.setProposedEndTime(LocalTime.of(12, 0));
        cr.setProposedAttendees(120);
        cr.setReason("Schedule adjustment");
        cr = changeRequestRepository.save(cr);

        Long venueId = venue.getId();
        Long bookingId = booking.getId();
        Long crId = cr.getId();

        mockMvc.perform(delete("/api/venues/{id}", venueId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // Venue record must genuinely be deleted from the database and Admin Venues list
        assertTrue(venueRepository.findById(venueId).isEmpty());
        mockMvc.perform(get("/api/venues/admin/all")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", not(hasItem(venueId.intValue()))));

        // Booking audit record remains intact, cancelled, and preserves venue metadata
        Booking persistedBooking = bookingRepository.findById(bookingId).orElseThrow();
        assertNull(persistedBooking.getVenue());
        assertEquals(BookingStatus.CANCELLED, persistedBooking.getStatus());
        assertEquals("Deletable Auditorium", persistedBooking.getEffectiveVenueName());
        assertEquals(VenueType.AUDITORIUM, persistedBooking.getEffectiveVenueType());
        assertEquals("New Block, Ground Floor, Room A-105", persistedBooking.getEffectiveVenueLocation());
        assertEquals(300, persistedBooking.getEffectiveVenueCapacity());

        BookingResponse dto = bookingService.getBookingById(bookingId, admin, true);
        assertEquals("Deletable Auditorium", dto.getVenueName());
        assertNull(dto.getVenueId());

        // Re-creating a venue with the same name succeeds now that the original record was deleted
        Venue recreated = venueRepository.save(new Venue(
                "Deletable Auditorium",
                VenueType.AUDITORIUM,
                "New Block",
                "Ground Floor",
                "A-105",
                300,
                "Re-created venue",
                "Projector",
                null
        ));
        assertNotNull(recreated.getId());
        assertNotEquals(venueId, recreated.getId());

        // Change request audit record remains intact, rejected, and preserves venue name snapshots
        EventChangeRequest persistedCr = changeRequestRepository.findById(crId).orElseThrow();
        assertNull(persistedCr.getCurrentVenue());
        assertNull(persistedCr.getProposedVenue());
        assertEquals(ChangeRequestStatus.REJECTED, persistedCr.getStatus());
        assertEquals("Deletable Auditorium", persistedCr.getEffectiveCurrentVenueName());
        assertEquals("Deletable Auditorium", persistedCr.getEffectiveProposedVenueName());
        assertEquals(300, persistedCr.getEffectiveProposedVenueCapacity());
    }

    private User saveUser(String email, String role) {
        User u = new User(email, passwordEncoder.encode("Secret@123"), "Test User", null, "CSE", "Professor", "9876543210", role);
        u.setIsActive(true);
        u.setApprovalStatus("APPROVED");
        u.setProfileCompleted(true);
        return userRepository.saveAndFlush(u);
    }
}

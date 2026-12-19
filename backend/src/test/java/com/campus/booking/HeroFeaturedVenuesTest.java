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
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@SuppressWarnings("null")
class HeroFeaturedVenuesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private VenueMediaRepository venueMediaRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String adminJwt;
    private String facultyJwt;

    private Venue v1;
    private Venue v2;
    private Venue v3;
    private Venue v4;
    private Venue v5;
    private Venue inactiveVenue;

    private VenueMedia img1;
    private VenueMedia img1Alt;
    private VenueMedia pano2;
    private VenueMedia img2;
    private VenueMedia badAspectPano;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        venueMediaRepository.deleteAll();
        venueRepository.deleteAll();
        userRepository.deleteAll();

        User admin = new User("admin.hero@ksit.edu.in", passwordEncoder.encode("Admin@1234"),
                "Hero Admin", "ADM-H1", "Administration", "Admin", "9999999991", "ROLE_ADMIN");
        admin.setIsActive(true);
        admin.setApprovalStatus("APPROVED");
        admin.setProfileCompleted(true);
        admin = userRepository.save(admin);
        adminJwt = "Bearer " + jwtService.generateToken(new UserPrincipal(admin));

        User faculty = new User("faculty.hero@ksit.edu.in", passwordEncoder.encode("Faculty@1234"),
                "Hero Faculty", "FAC-H1", "CSE", "Professor", "9999999992", "ROLE_FACULTY");
        faculty.setIsActive(true);
        faculty.setApprovalStatus("APPROVED");
        faculty.setProfileCompleted(true);
        faculty = userRepository.save(faculty);
        facultyJwt = "Bearer " + jwtService.generateToken(new UserPrincipal(faculty));

        v1 = venueRepository.save(new Venue("Main Auditorium", VenueType.AUDITORIUM, "New Block", "Ground Floor", "A-01", 600, "Large auditorium", "Projector, Dolby Audio, AC", null));
        v2 = venueRepository.save(new Venue("CSE Seminar Hall", VenueType.SEMINAR_HALL, "Old Block", "2nd Floor", "204", 120, "Dept hall", "Smart Board, Mic", null));
        v3 = venueRepository.save(new Venue("Board Conference Suite", VenueType.CONFERENCE_HALL, "New Block", "1st Floor", "105", 40, "Executive room", "Video Conferencing, Wi-Fi", null));
        v4 = venueRepository.save(new Venue("AI Robotics Lab", VenueType.LABORATORY, "New Block", "3rd Floor", "302", 60, "Research lab", "Workstations, GPU Nodes", null));
        v5 = venueRepository.save(new Venue("ECE Colloquium Hall", VenueType.SEMINAR_HALL, "Old Block", "1st Floor", "112", 150, "Department seminar", "Projector, Sound System", null));

        inactiveVenue = new Venue("Old Maintenance Hall", VenueType.SEMINAR_HALL, "Old Block", "Ground Floor", "G-02", 80, "Closed", "Chairs", null);
        inactiveVenue.setIsActive(false);
        inactiveVenue = venueRepository.save(inactiveVenue);

        // Attach primary & secondary images + panorama assets
        img1 = new VenueMedia();
        img1.setVenue(v1);
        img1.setMediaType(VenueMediaType.IMAGE);
        img1.setSourceType(VenueMediaSourceType.URL);
        img1.setMediaUrl("https://cdn.example.edu/auditorium.jpg");
        img1.setCaption("Stage View");
        img1.setDisplayOrder(0);
        img1.setIsPrimary(true);
        img1 = venueMediaRepository.save(img1);

        img1Alt = new VenueMedia();
        img1Alt.setVenue(v1);
        img1Alt.setMediaType(VenueMediaType.IMAGE);
        img1Alt.setSourceType(VenueMediaSourceType.URL);
        img1Alt.setMediaUrl("https://cdn.example.edu/auditorium-balcony.jpg");
        img1Alt.setCaption("Balcony View");
        img1Alt.setDisplayOrder(1);
        img1Alt.setIsPrimary(false);
        img1Alt = venueMediaRepository.save(img1Alt);

        img2 = new VenueMedia();
        img2.setVenue(v2);
        img2.setMediaType(VenueMediaType.IMAGE);
        img2.setSourceType(VenueMediaSourceType.URL);
        img2.setMediaUrl("https://cdn.example.edu/seminar-photo.jpg");
        img2.setCaption("Seminar Seating");
        img2.setDisplayOrder(0);
        img2.setIsPrimary(true);
        img2 = venueMediaRepository.save(img2);

        pano2 = new VenueMedia();
        pano2.setVenue(v2);
        pano2.setMediaType(VenueMediaType.PANORAMA);
        pano2.setSourceType(VenueMediaSourceType.URL);
        pano2.setMediaUrl("https://cdn.example.edu/seminar-pano.jpg");
        pano2.setCaption("360 Hall Tour");
        pano2.setDisplayOrder(0);
        pano2.setIsPrimary(false);
        pano2 = venueMediaRepository.save(pano2);

        badAspectPano = new VenueMedia();
        badAspectPano.setVenue(v3);
        badAspectPano.setMediaType(VenueMediaType.PANORAMA);
        badAspectPano.setSourceType(VenueMediaSourceType.UPLOAD);
        badAspectPano.setMediaUrl("/api/venues/media/files/bad.jpg");
        badAspectPano.setWidth(800);
        badAspectPano.setHeight(600);
        badAspectPano.setDisplayOrder(0);
        badAspectPano.setIsPrimary(false);
        badAspectPano = venueMediaRepository.save(badAspectPano);
    }

    @Test
    @DisplayName("Public featured endpoint returns empty initially, and non-admins cannot modify featured venues")
    void featuredAccessControlAndEmptyState() throws Exception {
        mockMvc.perform(get("/api/venues/featured"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));

        // Unauthenticated PUT rejected (401)
        mockMvc.perform(put("/api/venues/featured")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"venueIds\":[" + v1.getId() + "]}"))
                .andExpect(status().isUnauthorized());

        // Faculty PUT rejected (403)
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", facultyJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"venueIds\":[" + v1.getId() + "]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Admin can select and reorder more than 4 featured venues, and inactive/deleted venues are excluded")
    void adminFeaturedUnlimitedSelectionOrderingAndSafety() throws Exception {
        // Admin cannot feature an inactive venue
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"venueIds\":[" + v1.getId() + "," + inactiveVenue.getId() + "]}"))
                .andExpect(status().isBadRequest());

        // Admin features 5 venues in custom order (proves no 4-venue limit)
        String order5Payload = String.format(
                "{\"venueIds\":[%d,%d,%d,%d,%d]}",
                v4.getId(), v1.getId(), v5.getId(), v2.getId(), v3.getId()
        );
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(order5Payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(5)))
                .andExpect(jsonPath("$.data[0].id").value(v4.getId()))
                .andExpect(jsonPath("$.data[1].id").value(v1.getId()))
                .andExpect(jsonPath("$.data[1].imageUrl").value("https://cdn.example.edu/auditorium.jpg"))
                .andExpect(jsonPath("$.data[3].id").value(v2.getId()))
                .andExpect(jsonPath("$.data[3].imageUrl").value("https://cdn.example.edu/seminar-photo.jpg"));

        // Public GET reflects exact order
        mockMvc.perform(get("/api/venues/featured"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(5)))
                .andExpect(jsonPath("$.data[0].name").value("AI Robotics Lab"))
                .andExpect(jsonPath("$.data[1].name").value("Main Auditorium"))
                .andExpect(jsonPath("$.data[4].name").value("Board Conference Suite"));

        // Deactivating a featured venue excludes it from /api/venues/featured
        mockMvc.perform(patch("/api/venues/{id}/toggle-active", v4.getId())
                        .header("Authorization", adminJwt))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/venues/featured"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(4)))
                .andExpect(jsonPath("$.data[0].id").value(v1.getId()));

        // Deleting a featured venue excludes it cleanly
        mockMvc.perform(delete("/api/venues/{id}", v5.getId())
                        .header("Authorization", adminJwt))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/venues/featured"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(3)));

        // Admin can clear all featured venues
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    @DisplayName("Admin selects explicit photo or 360° panorama per venue, rejects invalid mode/ownership, and clears hero ref on media delete")
    void adminExplicitHeroMediaAndPanoramaValidation() throws Exception {
        // 1. Reject treating a standard IMAGE as PANORAMA
        String mismatchedModePayload = String.format(
                "{\"items\":[{\"venueId\":%d,\"mediaId\":%d,\"displayMode\":\"PANORAMA\"}]}",
                v1.getId(), img1.getId()
        );
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mismatchedModePayload))
                .andExpect(status().isBadRequest());

        // 2. Reject selecting media from a different venue
        String wrongVenuePayload = String.format(
                "{\"items\":[{\"venueId\":%d,\"mediaId\":%d,\"displayMode\":\"IMAGE\"}]}",
                v1.getId(), img2.getId()
        );
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongVenuePayload))
                .andExpect(status().isBadRequest());

        // 3. Reject non-2:1 uploaded panorama
        String badAspectPayload = String.format(
                "{\"items\":[{\"venueId\":%d,\"mediaId\":%d,\"displayMode\":\"PANORAMA\"}]}",
                v3.getId(), badAspectPano.getId()
        );
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badAspectPayload))
                .andExpect(status().isBadRequest());

        // 4. Reject missing explicit mediaId when items array is provided
        String missingMediaPayload = String.format(
                "{\"items\":[{\"venueId\":%d}]}",
                v1.getId()
        );
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingMediaPayload))
                .andExpect(status().isBadRequest());

        // 5. Mixed IMAGE (v1 -> img1) and PANORAMA (v2 -> pano2) persists accurately
        String mixedPayload = String.format(
                "{\"items\":[{\"venueId\":%d,\"mediaId\":%d,\"displayMode\":\"IMAGE\"},{\"venueId\":%d,\"mediaId\":%d,\"displayMode\":\"PANORAMA\"}]}",
                v1.getId(), img1.getId(), v2.getId(), pano2.getId()
        );
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mixedPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].heroMediaId").value(img1.getId()))
                .andExpect(jsonPath("$.data[0].heroDisplayMode").value("IMAGE"))
                .andExpect(jsonPath("$.data[0].heroMediaUrl").value("https://cdn.example.edu/auditorium.jpg"))
                .andExpect(jsonPath("$.data[1].heroMediaId").value(pano2.getId()))
                .andExpect(jsonPath("$.data[1].heroDisplayMode").value("PANORAMA"))
                .andExpect(jsonPath("$.data[1].heroMediaUrl").value("https://cdn.example.edu/seminar-pano.jpg"));

        // 6. Admin switches v1 from img1 to img1Alt without overwriting or duplicating media
        String updatedPayload = String.format(
                "{\"items\":[{\"venueId\":%d,\"mediaId\":%d,\"displayMode\":\"IMAGE\"},{\"venueId\":%d,\"mediaId\":%d,\"displayMode\":\"PANORAMA\"}]}",
                v1.getId(), img1Alt.getId(), v2.getId(), pano2.getId()
        );
        mockMvc.perform(put("/api/venues/featured")
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].heroMediaId").value(img1Alt.getId()))
                .andExpect(jsonPath("$.data[0].heroMediaUrl").value("https://cdn.example.edu/auditorium-balcony.jpg"))
                .andExpect(jsonPath("$.data[0].heroMediaCaption").value("Balcony View"));

        // 7. Deleting the selected hero media clears hero refs and returns null (no silent primary-photo fallback)
        mockMvc.perform(delete("/api/venues/{venueId}/media/{mediaId}", v1.getId(), img1Alt.getId())
                        .header("Authorization", adminJwt))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/venues/featured"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].id").value(v1.getId()))
                .andExpect(jsonPath("$.data[0].heroMediaId").isEmpty())
                .andExpect(jsonPath("$.data[0].heroDisplayMode").isEmpty())
                .andExpect(jsonPath("$.data[0].heroMediaUrl").isEmpty())
                .andExpect(jsonPath("$.data[1].heroMediaId").value(pano2.getId()))
                .andExpect(jsonPath("$.data[1].heroDisplayMode").value("PANORAMA"));
    }
}

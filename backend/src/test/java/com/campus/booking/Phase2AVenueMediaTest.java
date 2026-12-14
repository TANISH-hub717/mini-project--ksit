package com.campus.booking;

import com.campus.booking.dto.VenueRequest;
import com.campus.booking.dto.VenueResponse;
import com.campus.booking.entity.*;
import com.campus.booking.repository.*;
import com.campus.booking.security.JwtService;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.VenueService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@SuppressWarnings("null")
public class Phase2AVenueMediaTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private VenueRepository venueRepository;
    @Autowired private VenueMediaRepository venueMediaRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private VenueService venueService;

    private String adminJwt;
    private String facultyJwt;
    private Venue activeVenue;
    private Venue otherVenue;
    private Venue inactiveVenue;

    @BeforeEach
    void setUp() {
        venueMediaRepository.deleteAllInBatch();
        bookingRepository.deleteAllInBatch();
        venueRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();

        User admin = userRepository.save(new User(
                "admin-2a@ksit.edu.in", "encoded", "Admin 2A", "ADM-2A",
                "Admin", "Admin", "9000000010", "ROLE_ADMIN"
        ));
        User faculty = userRepository.save(new User(
                "faculty-2a@ksit.edu.in", "encoded", "Faculty 2A", "FAC-2A",
                "CSE", "Professor", "9000000011", "ROLE_FACULTY"
        ));

        adminJwt = "Bearer " + jwtService.generateToken(new UserPrincipal(admin));
        facultyJwt = "Bearer " + jwtService.generateToken(new UserPrincipal(faculty));

        activeVenue = venueRepository.save(new Venue("Media Hall A", VenueType.AUDITORIUM, "Main", "1", "101", 300, "Desc", "Proj", "Instr"));
        otherVenue = venueRepository.save(new Venue("Media Hall B", VenueType.SEMINAR_HALL, "East", "2", "201", 120, "Desc", "Mic", "Instr"));
        Venue inact = new Venue("Inactive Hall C", VenueType.CONFERENCE_HALL, "West", "3", "301", 40, "Desc", "TV", "Instr");
        inact.setIsActive(false);
        inactiveVenue = venueRepository.save(inact);
    }

    private byte[] createTestPng(int width, int height) throws Exception {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, width, height);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    @DisplayName("Admin authorization enforced for all venue media write endpoints")
    void adminAuthorizationEnforced() throws Exception {
        String body = "{\"mediaUrl\":\"https://example.com/hall.jpg\",\"mediaType\":\"IMAGE\"}";

        mockMvc.perform(post("/api/venues/{id}/media/url", activeVenue.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/venues/{id}/media/url", activeVenue.getId())
                        .header("Authorization", facultyJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        MockMultipartFile file = new MockMultipartFile("file", "photo.png", "image/png", createTestPng(40, 30));
        mockMvc.perform(multipart("/api/venues/{id}/media/upload", activeVenue.getId())
                        .file(file)
                        .header("Authorization", facultyJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Public/faculty retrieval works for active venues and hides inactive venue media")
    void publicAndFacultyMediaRetrievalAccessRules() throws Exception {
        mockMvc.perform(post("/api/venues/{id}/media/url", activeVenue.getId())
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaUrl\":\"https://example.com/a.jpg\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/venues/{id}/media/url", inactiveVenue.getId())
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaUrl\":\"https://example.com/inact.jpg\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/venues/{id}/media", activeVenue.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(get("/api/venues/{id}/media", inactiveVenue.getId())
                        .header("Authorization", facultyJwt))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/venues/{id}/media", inactiveVenue.getId())
                        .header("Authorization", adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    @DisplayName("Unsafe URL schemes (javascript:, file:, data:) are rejected")
    void unsafeUrlSchemesRejected() throws Exception {
        for (String badUrl : List.of("javascript:alert(1)", "file:///etc/passwd", "data:image/png;base64,AAAA", "/relative/path.png")) {
            mockMvc.perform(post("/api/venues/{id}/media/url", activeVenue.getId())
                            .header("Authorization", adminJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"mediaUrl\":\"" + badUrl + "\"}"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("SVG, fake image extensions, and oversized files are rejected; valid raster upload works and serves cleanly")
    void mimeAndSizeValidationAndUploadServing() throws Exception {
        MockMultipartFile svgFile = new MockMultipartFile(
                "file", "evil.png", "image/png", "<svg onload=\"alert(1)\"></svg>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/venues/{id}/media/upload", activeVenue.getId())
                        .file(svgFile)
                        .header("Authorization", adminJwt))
                .andExpect(status().isBadRequest());

        MockMultipartFile fakePng = new MockMultipartFile(
                "file", "fake.png", "image/png", "not-actually-a-png-file".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/venues/{id}/media/upload", activeVenue.getId())
                        .file(fakePng)
                        .header("Authorization", adminJwt))
                .andExpect(status().isBadRequest());

        byte[] oversized = new byte[11 * 1024 * 1024];
        MockMultipartFile tooBig = new MockMultipartFile("file", "big.png", "image/png", oversized);
        mockMvc.perform(multipart("/api/venues/{id}/media/upload", activeVenue.getId())
                        .file(tooBig)
                        .header("Authorization", adminJwt))
                .andExpect(status().isBadRequest());

        MockMultipartFile validPng = new MockMultipartFile("file", "stage.png", "image/png", createTestPng(64, 48));
        MvcResult uploadRes = mockMvc.perform(multipart("/api/venues/{id}/media/upload", activeVenue.getId())
                        .file(validPng)
                        .param("caption", "Main stage")
                        .header("Authorization", adminJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.isPrimary").value(true))
                .andExpect(jsonPath("$.data.width").value(64))
                .andExpect(jsonPath("$.data.height").value(48))
                .andReturn();

        JsonNode dataNode = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("data");
        String mediaUrl = dataNode.get("mediaUrl").asText();
        assertTrue(mediaUrl.startsWith("/api/venues/" + activeVenue.getId() + "/media/files/"));

        mockMvc.perform(get(mediaUrl))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Multiple images, single primary invariant, single panorama invariant, ordering, deletion, and cross-venue isolation")
    void galleryInvariantsOrderingDeletionAndCrossVenueIsolation() throws Exception {
        MvcResult r1 = mockMvc.perform(post("/api/venues/{id}/media/url", activeVenue.getId())
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaUrl\":\"https://example.com/1.jpg\",\"caption\":\"First\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.isPrimary").value(true))
                .andReturn();
        long id1 = objectMapper.readTree(r1.getResponse().getContentAsString()).get("data").get("id").asLong();

        MvcResult r2 = mockMvc.perform(post("/api/venues/{id}/media/url", activeVenue.getId())
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaUrl\":\"https://example.com/2.jpg\",\"caption\":\"Second\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.isPrimary").value(false))
                .andReturn();
        long id2 = objectMapper.readTree(r2.getResponse().getContentAsString()).get("data").get("id").asLong();

        // Cross-venue isolation: cannot modify or delete venue A's media under venue B
        mockMvc.perform(put("/api/venues/{vid}/media/{mid}/primary", otherVenue.getId(), id2)
                        .header("Authorization", adminJwt))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/venues/{vid}/media/{mid}", otherVenue.getId(), id1)
                        .header("Authorization", adminJwt))
                .andExpect(status().isNotFound());

        // Set image 2 as primary -> image 1 must become non-primary
        mockMvc.perform(put("/api/venues/{vid}/media/{mid}/primary", activeVenue.getId(), id2)
                        .header("Authorization", adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isPrimary").value(true));

        List<VenueMedia> imgs = venueMediaRepository.findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(activeVenue.getId(), VenueMediaType.IMAGE);
        assertEquals(1, imgs.stream().filter(m -> Boolean.TRUE.equals(m.getIsPrimary())).count());

        // Add first panorama, then replace with second -> only 1 panorama exists
        mockMvc.perform(post("/api/venues/{id}/media/url", activeVenue.getId())
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaUrl\":\"https://example.com/pano1.jpg\",\"mediaType\":\"PANORAMA\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/venues/{id}/media/url", activeVenue.getId())
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mediaUrl\":\"https://example.com/pano2.jpg\",\"mediaType\":\"PANORAMA\"}"))
                .andExpect(status().isCreated());

        List<VenueMedia> panos = venueMediaRepository.findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(activeVenue.getId(), VenueMediaType.PANORAMA);
        assertEquals(1, panos.size());
        assertEquals("https://example.com/pano2.jpg", panos.get(0).getMediaUrl());

        // Reorder image 2 ahead of image 1 and delete primary (image 2) -> image 1 becomes primary
        mockMvc.perform(put("/api/venues/{vid}/media/{mid}", activeVenue.getId(), id2)
                        .header("Authorization", adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayOrder\":0,\"caption\":\"Updated Second\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/venues/{vid}/media/{mid}", activeVenue.getId(), id2)
                        .header("Authorization", adminJwt))
                .andExpect(status().isOk());

        VenueMedia remaining = venueMediaRepository.findById(id1).orElseThrow();
        assertTrue(Boolean.TRUE.equals(remaining.getIsPrimary()));
    }

    @Test
    @DisplayName("Legacy VenueRequest.imageUrl persists via venue_media and populates VenueResponse.imageUrl")
    void legacyImageUrlPersistsAndPopulatesVenueResponse() {
        VenueRequest req = new VenueRequest();
        req.setName("Legacy Img Hall");
        req.setType(VenueType.CONFERENCE_HALL);
        req.setBuilding("Main");
        req.setFloor("2");
        req.setCapacity(80);
        req.setImageUrl("https://example.com/legacy-cover.jpg");

        VenueResponse created = venueService.createVenue(req);
        assertEquals("https://example.com/legacy-cover.jpg", created.getImageUrl());

        VenueResponse fetched = venueService.getVenueById(created.getId());
        assertEquals("https://example.com/legacy-cover.jpg", fetched.getImageUrl());
    }

    @Test
    @DisplayName("Panorama upload enforces 2:1 equirectangular aspect ratio and rejects ordinary photos")
    void panoramaAspectRatioValidation() throws Exception {
        MockMultipartFile ordinary4x3 = new MockMultipartFile("file", "room.png", "image/png", createTestPng(160, 120));
        mockMvc.perform(multipart("/api/venues/{id}/media/upload", activeVenue.getId())
                        .file(ordinary4x3)
                        .param("mediaType", "PANORAMA")
                        .header("Authorization", adminJwt))
                .andExpect(status().isBadRequest());

        assertTrue(venueMediaRepository
                .findByVenueIdAndMediaTypeOrderByDisplayOrderAscIdAsc(activeVenue.getId(), VenueMediaType.PANORAMA)
                .isEmpty());

        MockMultipartFile valid2to1 = new MockMultipartFile("file", "pano.png", "image/png", createTestPng(200, 100));
        mockMvc.perform(multipart("/api/venues/{id}/media/upload", activeVenue.getId())
                        .file(valid2to1)
                        .param("mediaType", "PANORAMA")
                        .param("caption", "360 View")
                        .header("Authorization", adminJwt))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.mediaType").value("PANORAMA"))
                .andExpect(jsonPath("$.data.width").value(200))
                .andExpect(jsonPath("$.data.height").value(100));
    }
}

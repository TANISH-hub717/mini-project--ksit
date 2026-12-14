package com.campus.booking;

import com.campus.booking.config.DemoDataInitializer;
import com.campus.booking.config.MediaStorageProperties;
import com.campus.booking.entity.BookingReferenceCounter;
import com.campus.booking.entity.VenueMedia;
import com.campus.booking.entity.VenueMediaSourceType;
import com.campus.booking.entity.VenueMediaType;
import com.campus.booking.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@SuppressWarnings("null")
public class DemoSeedInitializerTest {

    @Autowired private UserRepository userRepository;
    @Autowired private DepartmentCellRepository departmentCellRepository;
    @Autowired private VenueRepository venueRepository;
    @Autowired private VenueMediaRepository venueMediaRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private EventChangeRequestRepository changeRequestRepository;
    @Autowired private EventHistoryRepository eventHistoryRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private BookingReferenceCounterRepository counterRepository;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;

    @TempDir
    Path tempUploadDir;

    private DemoDataInitializer initializer;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAllInBatch();
        eventHistoryRepository.deleteAllInBatch();
        changeRequestRepository.deleteAllInBatch();
        bookingRepository.deleteAllInBatch();
        venueMediaRepository.deleteAllInBatch();
        venueRepository.deleteAllInBatch();
        departmentCellRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        counterRepository.deleteAllInBatch();

        MediaStorageProperties props = new MediaStorageProperties();
        props.setLocalDir(tempUploadDir.toString());

        initializer = new DemoDataInitializer(
                userRepository,
                departmentCellRepository,
                venueRepository,
                venueMediaRepository,
                bookingRepository,
                changeRequestRepository,
                eventHistoryRepository,
                notificationRepository,
                counterRepository,
                props,
                objectMapper,
                passwordEncoder
        );
    }

    @Test
    @DisplayName("Curated seed populates fresh DB with media/panoramas and skips already-populated DB")
    void seedsFreshDbAndSkipsExistingDb() {
        initializer.initializeDemoData();

        assertEquals(2, userRepository.count());
        assertEquals(3, departmentCellRepository.count());
        assertEquals(5, venueRepository.count());
        assertEquals(7, venueMediaRepository.count());
        assertEquals(3, bookingRepository.count());
        assertEquals(1, changeRequestRepository.count());
        assertEquals(6, eventHistoryRepository.count());
        assertEquals(3, notificationRepository.count());

        BookingReferenceCounter counter = counterRepository.findById(1).orElseThrow();
        assertEquals(4, counter.getNextSeq());

        // Verify all uploaded media files (photos + 360 panorama) were copied to the configured media directory
        List<VenueMedia> uploaded = venueMediaRepository.findAll().stream()
                .filter(m -> m.getSourceType() == VenueMediaSourceType.UPLOAD)
                .toList();
        assertEquals(6, uploaded.size());
        for (VenueMedia m : uploaded) {
            Path file = tempUploadDir.resolve(m.getStorageKey());
            assertTrue(Files.exists(file), "Seeded media file missing: " + file);
        }
        assertTrue(venueMediaRepository.findAll().stream().anyMatch(m -> m.getMediaType() == VenueMediaType.PANORAMA));

        // Second run against already-populated DB must skip seeding and preserve exact counts
        initializer.initializeDemoData();

        assertEquals(2, userRepository.count());
        assertEquals(5, venueRepository.count());
        assertEquals(7, venueMediaRepository.count());
        assertEquals(3, bookingRepository.count());
        assertEquals(1, changeRequestRepository.count());
        assertEquals(6, eventHistoryRepository.count());
        assertEquals(3, notificationRepository.count());
    }
}

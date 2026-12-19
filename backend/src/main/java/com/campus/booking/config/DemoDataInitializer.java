package com.campus.booking.config;

import com.campus.booking.entity.*;
import com.campus.booking.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;

@Component
@Profile({ "h2", "h2file", "dev" })
@ConditionalOnProperty(name = "app.demo-seed.enabled", havingValue = "true", matchIfMissing = false)
@SuppressWarnings("null")
public class DemoDataInitializer {

        private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

        private final UserRepository userRepository;
        private final DepartmentCellRepository departmentCellRepository;
        private final VenueRepository venueRepository;
        private final VenueMediaRepository venueMediaRepository;
        private final BookingRepository bookingRepository;
        private final EventChangeRequestRepository changeRequestRepository;
        private final EventHistoryRepository eventHistoryRepository;
        private final NotificationRepository notificationRepository;
        private final BookingReferenceCounterRepository counterRepository;
        private final MediaStorageProperties mediaStorageProperties;
        private final ObjectMapper objectMapper;
        private final PasswordEncoder passwordEncoder;

        public DemoDataInitializer(UserRepository userRepository,
                        DepartmentCellRepository departmentCellRepository,
                        VenueRepository venueRepository,
                        VenueMediaRepository venueMediaRepository,
                        BookingRepository bookingRepository,
                        EventChangeRequestRepository changeRequestRepository,
                        EventHistoryRepository eventHistoryRepository,
                        NotificationRepository notificationRepository,
                        BookingReferenceCounterRepository counterRepository,
                        MediaStorageProperties mediaStorageProperties,
                        ObjectMapper objectMapper,
                        PasswordEncoder passwordEncoder) {
                this.userRepository = userRepository;
                this.departmentCellRepository = departmentCellRepository;
                this.venueRepository = venueRepository;
                this.venueMediaRepository = venueMediaRepository;
                this.bookingRepository = bookingRepository;
                this.changeRequestRepository = changeRequestRepository;
                this.eventHistoryRepository = eventHistoryRepository;
                this.notificationRepository = notificationRepository;
                this.counterRepository = counterRepository;
                this.mediaStorageProperties = mediaStorageProperties;
                this.objectMapper = objectMapper;
                this.passwordEncoder = passwordEncoder;
        }

        @EventListener(ApplicationReadyEvent.class)
        @Transactional
        public void initializeDemoData() {
                log.info("Checking and provisioning Presentation Demo Accounts...");

                // 1. Provision Demo Admin
                User admin = userRepository.findByEmailIgnoreCase("admin@campus.edu")
                                .orElseGet(() -> {
                                        User newAdmin = new User(
                                                        "admin@campus.edu",
                                                        passwordEncoder.encode("Admin@123"),
                                                        "Campus Administrator",
                                                        "ADM-001",
                                                        "Administration",
                                                        "System Administrator",
                                                        "+91 0000000000",
                                                        "ROLE_ADMIN");
                                        log.info("Created Demo Admin: admin@campus.edu / Admin@123");
                                        return userRepository.save(newAdmin);
                                });

                // 2. Provision Demo Departments (only if no departments exist yet)
                if (departmentCellRepository.count() == 0) {
                        getOrCreateDepartment("Computer Science & Engineering", DepartmentType.DEPARTMENT,
                                        "Department of Computer Science & Engineering", admin);
                        getOrCreateDepartment("Electronics & Communication", DepartmentType.DEPARTMENT,
                                        "Department of Electronics & Communication", admin);
                        getOrCreateDepartment("Mechanical Engineering", DepartmentType.DEPARTMENT,
                                        "Department of Mechanical Engineering", admin);
                }

                // 3. Provision Demo Faculty
                User faculty = userRepository.findByEmailIgnoreCase("faculty@campus.edu")
                                .orElseGet(() -> {
                                        User newFaculty = new User(
                                                        "faculty@campus.edu",
                                                        passwordEncoder.encode("Faculty@123"),
                                                        "Rajesh",
                                                        "FAC-102",
                                                        "Computer Science & Engineering",
                                                        "Assistant Professor",
                                                        "+91 0000000000",
                                                        "ROLE_FACULTY");
                                        log.info("Created Demo Faculty: faculty@campus.edu / Faculty@123");
                                        return userRepository.save(newFaculty);
                                });

                // 4. Populate curated demo venues, media, bookings, lifecycle & notifications ONLY on an empty database
                if (venueRepository.count() == 0 && bookingRepository.count() == 0) {
                        seedCuratedDemoDataset(admin, faculty);
                } else {
                        log.info("Existing venues/bookings detected; skipping curated demo seed to preserve local data.");
                }

                log.info("Presentation Demo Accounts Provisioning completed successfully.");
        }

        private void seedCuratedDemoDataset(User admin, User faculty) {
                ClassPathResource seedResource = new ClassPathResource("seed/demo-seed.json");
                if (!seedResource.exists()) {
                        log.warn("Curated seed file classpath:seed/demo-seed.json not found; skipping.");
                        return;
                }

                try (InputStream is = seedResource.getInputStream()) {
                        JsonNode root = objectMapper.readTree(is);
                        Map<String, Venue> venuesByKey = new HashMap<>();
                        Map<String, Booking> bookingsByKey = new HashMap<>();

                        Path uploadRoot = Paths.get(mediaStorageProperties.getLocalDir()).toAbsolutePath().normalize();

                        // Venues & Media
                        for (JsonNode vNode : root.path("venues")) {
                                Venue v = new Venue(
                                                vNode.path("name").asText(),
                                                VenueType.valueOf(vNode.path("type").asText()),
                                                vNode.path("building").asText(),
                                                vNode.path("floor").asText(),
                                                vNode.path("roomNumber").isNull() ? null : vNode.path("roomNumber").asText(),
                                                vNode.path("capacity").asInt(),
                                                vNode.path("description").isNull() ? null : vNode.path("description").asText(),
                                                vNode.path("equipment").isNull() ? null : vNode.path("equipment").asText(),
                                                vNode.path("bookingInstructions").isNull() ? null : vNode.path("bookingInstructions").asText()
                                );
                                Venue savedVenue = venueRepository.save(v);
                                venuesByKey.put(vNode.path("key").asText(), savedVenue);

                                for (JsonNode mNode : vNode.path("media")) {
                                        VenueMedia media = new VenueMedia();
                                        media.setVenue(savedVenue);
                                        media.setMediaType(VenueMediaType.valueOf(mNode.path("mediaType").asText()));
                                        VenueMediaSourceType sourceType = VenueMediaSourceType.valueOf(mNode.path("sourceType").asText());
                                        media.setSourceType(sourceType);
                                        media.setCaption(mNode.path("caption").isNull() ? null : mNode.path("caption").asText());
                                        media.setDisplayOrder(mNode.path("displayOrder").asInt(0));
                                        media.setIsPrimary(mNode.path("isPrimary").asBoolean(false));

                                        if (sourceType == VenueMediaSourceType.UPLOAD) {
                                                String fileName = mNode.path("fileName").asText();
                                                String seedPath = mNode.path("seedPath").asText();
                                                String storageKey = "venues/" + savedVenue.getId() + "/" + fileName;
                                                Path targetFile = uploadRoot.resolve(storageKey).normalize();
                                                if (targetFile.startsWith(uploadRoot)) {
                                                        Files.createDirectories(targetFile.getParent());
                                                        if (!Files.exists(targetFile)) {
                                                                ClassPathResource asset = new ClassPathResource(seedPath);
                                                                if (asset.exists()) {
                                                                        try (InputStream assetIn = asset.getInputStream()) {
                                                                                Files.copy(assetIn, targetFile);
                                                                        }
                                                                }
                                                        }
                                                }
                                                media.setStorageKey(storageKey);
                                                media.setMediaUrl("/api/venues/" + savedVenue.getId() + "/media/files/" + fileName);
                                                media.setMimeType(mNode.path("mimeType").asText("image/png"));
                                                if (Files.exists(targetFile)) {
                                                        media.setFileSize(Files.size(targetFile));
                                                }
                                        } else {
                                                media.setMediaUrl(mNode.path("mediaUrl").asText());
                                        }
                                        venueMediaRepository.save(media);
                                }
                        }

                        // Bookings
                        for (JsonNode bNode : root.path("bookings")) {
                                Venue venue = venuesByKey.get(bNode.path("venueKey").asText());
                                DepartmentCell dept = getOrCreateDepartment(
                                                bNode.path("departmentName").asText("Computer Science & Engineering"),
                                                DepartmentType.DEPARTMENT,
                                                "Academic Department",
                                                admin);
                                Booking b = new Booking();
                                b.setBookingReference(bNode.path("bookingReference").asText());
                                b.setVenue(venue);
                                b.setUser(faculty);
                                b.setDepartmentCell(dept);
                                b.setTitle(bNode.path("title").asText());
                                b.setPurpose(bNode.path("purpose").isNull() ? null : bNode.path("purpose").asText());
                                b.setEventDate(LocalDate.parse(bNode.path("eventDate").asText()));
                                b.setStartTime(LocalTime.parse(bNode.path("startTime").asText()));
                                b.setEndTime(LocalTime.parse(bNode.path("endTime").asText()));
                                b.setWholeDay(bNode.path("wholeDay").asBoolean(false));
                                b.setAttendees(bNode.path("attendees").asInt());
                                b.setEquipmentRequirements(bNode.path("equipmentRequirements").isNull() ? null : bNode.path("equipmentRequirements").asText());
                                BookingStatus status = BookingStatus.valueOf(bNode.path("status").asText("PENDING"));
                                b.setStatus(status);
                                if (status == BookingStatus.APPROVED) {
                                        b.setApprovedBy(admin);
                                }
                                Booking savedBooking = bookingRepository.save(b);
                                bookingsByKey.put(bNode.path("key").asText(), savedBooking);
                        }

                        // Change Requests
                        for (JsonNode crNode : root.path("changeRequests")) {
                                Booking target = bookingsByKey.get(crNode.path("bookingKey").asText());
                                if (target == null) continue;
                                EventChangeRequest cr = new EventChangeRequest();
                                cr.setBooking(target);
                                cr.setRequestedBy(faculty);
                                cr.setRequestType(ChangeRequestType.valueOf(crNode.path("requestType").asText()));
                                cr.setStatus(ChangeRequestStatus.valueOf(crNode.path("status").asText("PENDING")));
                                cr.setCurrentVenue(target.getVenue());
                                cr.setCurrentEventDate(target.getEventDate());
                                cr.setCurrentStartTime(target.getStartTime());
                                cr.setCurrentEndTime(target.getEndTime());
                                cr.setCurrentAttendees(target.getAttendees());
                                cr.setCurrentWholeDay(Boolean.TRUE.equals(target.getWholeDay()));
                                cr.setProposedVenue(target.getVenue());
                                cr.setProposedEventDate(target.getEventDate());
                                cr.setProposedStartTime(LocalTime.parse(crNode.path("proposedStartTime").asText()));
                                cr.setProposedEndTime(LocalTime.parse(crNode.path("proposedEndTime").asText()));
                                cr.setProposedWholeDay(crNode.path("proposedWholeDay").asBoolean(false));
                                cr.setProposedAttendees(crNode.path("proposedAttendees").asInt(target.getAttendees()));
                                cr.setReason(crNode.path("reason").asText());
                                cr.setRemarks(crNode.path("remarks").isNull() ? null : crNode.path("remarks").asText());
                                changeRequestRepository.save(cr);
                        }

                        // Event History
                        for (JsonNode hNode : root.path("eventHistory")) {
                                Booking target = bookingsByKey.get(hNode.path("bookingKey").asText());
                                if (target == null) continue;
                                boolean isAdminActor = "ROLE_ADMIN".equals(hNode.path("actorRole").asText());
                                User actor = isAdminActor ? admin : faculty;
                                eventHistoryRepository.save(new EventHistory(
                                                target,
                                                hNode.path("actionType").asText(),
                                                hNode.path("previousValue").isNull() ? null : hNode.path("previousValue").asText(),
                                                hNode.path("newValue").isNull() ? null : hNode.path("newValue").asText(),
                                                actor,
                                                actor.getFullName(),
                                                actor.getRole(),
                                                hNode.path("reason").isNull() ? null : hNode.path("reason").asText()
                                ));
                        }

                        // Notifications
                        for (JsonNode nNode : root.path("notifications")) {
                                Booking target = bookingsByKey.get(nNode.path("bookingKey").asText());
                                User recipient = "ROLE_ADMIN".equals(nNode.path("recipientRole").asText()) ? admin : faculty;
                                notificationRepository.save(new Notification(
                                                recipient,
                                                target,
                                                nNode.path("title").asText(),
                                                nNode.path("message").asText(),
                                                nNode.path("notificationType").asText()
                                ));
                        }

                        // Initialize Booking Reference Counter consistently
                        int nextSeq = root.path("nextBookingSeq").asInt(1);
                        BookingReferenceCounter counter = counterRepository.findById(1)
                                        .orElse(new BookingReferenceCounter(1, nextSeq));
                        if (counter.getNextSeq() < nextSeq) {
                                counter.setNextSeq(nextSeq);
                        }
                        counterRepository.save(counter);

                        log.info("Curated demo seed dataset loaded: {} venues, {} bookings.", venuesByKey.size(), bookingsByKey.size());
                } catch (IOException ex) {
                        throw new IllegalStateException("Failed to load curated demo seed dataset", ex);
                }
        }

        private DepartmentCell getOrCreateDepartment(String name, DepartmentType type, String desc, User admin) {
                return departmentCellRepository.findByNameIgnoreCase(name)
                                .orElseGet(() -> departmentCellRepository
                                                .save(new DepartmentCell(name, type, desc, admin)));
        }
}

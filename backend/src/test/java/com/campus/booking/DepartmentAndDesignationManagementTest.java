package com.campus.booking;

import com.campus.booking.dto.DepartmentCellRequest;
import com.campus.booking.dto.DepartmentCellResponse;
import com.campus.booking.dto.DesignationRequest;
import com.campus.booking.dto.DesignationResponse;
import com.campus.booking.entity.Booking;
import com.campus.booking.entity.BookingStatus;
import com.campus.booking.entity.DepartmentCell;
import com.campus.booking.entity.DepartmentType;
import com.campus.booking.entity.User;
import com.campus.booking.entity.Venue;
import com.campus.booking.entity.VenueType;
import com.campus.booking.exception.BadRequestException;
import com.campus.booking.repository.BookingRepository;
import com.campus.booking.repository.DepartmentCellRepository;
import com.campus.booking.repository.DesignationRepository;
import com.campus.booking.repository.UserRepository;
import com.campus.booking.repository.VenueRepository;
import com.campus.booking.service.DepartmentCellService;
import com.campus.booking.service.DesignationService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DepartmentAndDesignationManagementTest {

    @Autowired
    private DepartmentCellService departmentCellService;

    @Autowired
    private DesignationService designationService;

    @Autowired
    private DepartmentCellRepository departmentCellRepository;

    @Autowired
    private DesignationRepository designationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void departmentCrud_renamePropagation_referenceProtection_andSafeReassignment() {
        User admin = saveUser("admin.dept.qa@ksit.edu.in", "ROLE_ADMIN", "Administration", "System Administrator");

        DepartmentCellRequest cseReq = new DepartmentCellRequest();
        cseReq.setName("QA-CSE");
        cseReq.setType(DepartmentType.DEPARTMENT);
        cseReq.setDescription("Computer Science");
        DepartmentCellResponse cse = departmentCellService.createDepartment(cseReq, admin);

        DepartmentCellRequest eceReq = new DepartmentCellRequest();
        eceReq.setName("QA-ECE");
        eceReq.setType(DepartmentType.DEPARTMENT);
        DepartmentCellResponse ece = departmentCellService.createDepartment(eceReq, admin);

        DepartmentCellRequest unusedReq = new DepartmentCellRequest();
        unusedReq.setName("QA-Temporary Cell");
        unusedReq.setType(DepartmentType.CELL);
        DepartmentCellResponse unused = departmentCellService.createDepartment(unusedReq, admin);

        User faculty = saveUser("fac.dept.qa@ksit.edu.in", "ROLE_FACULTY", "QA-CSE", "Professor");

        Venue venue = new Venue("QA Main Hall", VenueType.AUDITORIUM, "Main Block", "Ground Floor", "A-101", 250, "Test Hall", "Projector", null);
        venue = venueRepository.save(venue);

        DepartmentCell cseEntity = departmentCellRepository.findById(cse.getId()).orElseThrow();
        Booking booking = new Booking(
                "KSIT-2026-DEPT-QA1", venue, faculty, cseEntity,
                "Tech Talk", "Annual seminar",
                LocalDate.now().plusDays(5), LocalTime.of(10, 0), LocalTime.of(12, 0),
                100, null, null, null
        );
        booking.setStatus(BookingStatus.APPROVED);
        bookingRepository.saveAndFlush(booking);

        // Renaming QA-CSE updates existing faculty.department automatically
        DepartmentCellRequest renameReq = new DepartmentCellRequest();
        renameReq.setName("QA Computer Science & Engineering");
        renameReq.setType(DepartmentType.DEPARTMENT);
        DepartmentCellResponse renamed = departmentCellService.updateDepartment(cse.getId(), renameReq);
        assertEquals("QA Computer Science & Engineering", renamed.getName());
        assertEquals(1L, renamed.getUserCount());
        assertEquals(1L, renamed.getBookingCount());

        User reloadedFaculty = userRepository.findById(faculty.getId()).orElseThrow();
        assertEquals("QA Computer Science & Engineering", reloadedFaculty.getDepartment());

        // Direct delete without reassignment must fail
        assertThrows(BadRequestException.class, () -> departmentCellService.deleteDepartment(cse.getId(), null));
        assertTrue(departmentCellRepository.findById(cse.getId()).isPresent());

        // Deactivate hides from public active list while keeping in admin list
        departmentCellService.toggleActive(unused.getId());
        assertFalse(departmentCellService.getAllActiveDepartments().stream().anyMatch(d -> d.getId().equals(unused.getId())));
        assertTrue(departmentCellService.getAllDepartmentsAdmin().stream().anyMatch(d -> d.getId().equals(unused.getId())));

        // Unreferenced entry can be deleted directly
        departmentCellService.deleteDepartment(unused.getId(), null);
        assertTrue(departmentCellRepository.findById(unused.getId()).isEmpty());

        // Delete with safe reassignment transfers both faculty and booking to QA-ECE
        departmentCellService.deleteDepartment(cse.getId(), ece.getId());
        assertTrue(departmentCellRepository.findById(cse.getId()).isEmpty());
        assertEquals("QA-ECE", userRepository.findById(faculty.getId()).orElseThrow().getDepartment());
        assertEquals(ece.getId(), bookingRepository.findById(booking.getId()).orElseThrow().getDepartmentCell().getId());
    }

    @Test
    void designationCrud_renamePropagation_referenceProtection_andSafeReassignment() {
        DesignationRequest profReq = new DesignationRequest();
        profReq.setTitle("QA Assistant Professor");
        profReq.setDescription("Faculty");
        DesignationResponse asstProf = designationService.createDesignation(profReq);

        DesignationRequest assocReq = new DesignationRequest();
        assocReq.setTitle("QA Associate Professor");
        DesignationResponse assocProf = designationService.createDesignation(assocReq);

        DesignationRequest tempReq = new DesignationRequest();
        tempReq.setTitle("QA Visiting Mentor");
        DesignationResponse temp = designationService.createDesignation(tempReq);

        User faculty = saveUser("fac.desig.qa@ksit.edu.in", "ROLE_FACULTY", "QA-CSE", "QA Assistant Professor");

        // Rename propagates to existing user
        DesignationRequest renameReq = new DesignationRequest();
        renameReq.setTitle("QA Senior Assistant Professor");
        DesignationResponse updated = designationService.updateDesignation(asstProf.getId(), renameReq);
        assertEquals("QA Senior Assistant Professor", updated.getTitle());
        assertEquals(1L, updated.getUserCount());
        assertEquals("QA Senior Assistant Professor", userRepository.findById(faculty.getId()).orElseThrow().getDesignation());

        // Direct delete without reassignment must fail while referenced
        assertThrows(BadRequestException.class, () -> designationService.deleteDesignation(asstProf.getId(), null));

        // Deactivate hides from public active list
        designationService.toggleActive(temp.getId());
        List<DesignationResponse> publicActive = designationService.getActiveDesignations();
        assertFalse(publicActive.stream().anyMatch(d -> d.getId().equals(temp.getId())));

        // Unreferenced delete succeeds
        designationService.deleteDesignation(temp.getId(), null);
        assertTrue(designationRepository.findById(temp.getId()).isEmpty());

        // Safe reassignment moves user to QA Associate Professor and removes source designation
        designationService.deleteDesignation(asstProf.getId(), assocProf.getId());
        assertTrue(designationRepository.findById(asstProf.getId()).isEmpty());
        assertEquals("QA Associate Professor", userRepository.findById(faculty.getId()).orElseThrow().getDesignation());
    }

    @Test
    void fileBasedH2Persistence_retainsAdminFacultyDepartmentsAndDesignationsAcrossReconnect(@TempDir Path tempDir) throws Exception {
        String dbFile = tempDir.resolve("campus_booking_persist_test").toAbsolutePath().toString().replace("\\", "/");
        String jdbcUrl = "jdbc:h2:file:" + dbFile + ";MODE=PostgreSQL;DB_CLOSE_DELAY=0";

        Flyway flyway = Flyway.configure()
                .dataSource(jdbcUrl, "sa", "")
                .locations("classpath:db/migration")
                .load();
        flyway.migrate();

        try (Connection conn = DriverManager.getConnection(jdbcUrl, "sa", "")) {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM designation")) {
                assertTrue(rs.next());
                assertEquals(0L, rs.getLong(1));
            }
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM department_cell")) {
                assertTrue(rs.next());
                assertEquals(0L, rs.getLong(1));
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO app_user (email, password_hash, full_name, department, designation, phone, role, is_active, approval_status, profile_completed, password_configured) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, 'APPROVED', TRUE, TRUE)")) {
                ps.setString(1, "admin.persist@ksit.edu.in");
                ps.setString(2, "hash");
                ps.setString(3, "Persistent Admin");
                ps.setString(4, "CSE");
                ps.setString(5, "Head of Department");
                ps.setString(6, "9876543210");
                ps.setString(7, "ROLE_ADMIN");
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO department_cell (name, type, is_active) VALUES ('CSE', 'DEPARTMENT', TRUE)")) {
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO designation (title, is_active) VALUES ('Head of Department', TRUE)")) {
                ps.executeUpdate();
            }
        }

        // Reconnect and re-run Flyway (simulating backend restart) -> records remain untouched
        Flyway restartFlyway = Flyway.configure()
                .dataSource(jdbcUrl, "sa", "")
                .locations("classpath:db/migration")
                .load();
        restartFlyway.migrate();

        try (Connection conn2 = DriverManager.getConnection(jdbcUrl, "sa", "");
             Statement st2 = conn2.createStatement()) {
            try (ResultSet rs = st2.executeQuery("SELECT COUNT(*) FROM app_user WHERE email = 'admin.persist@ksit.edu.in'")) {
                assertTrue(rs.next());
                assertEquals(1L, rs.getLong(1));
            }
            try (ResultSet rs = st2.executeQuery("SELECT COUNT(*) FROM department_cell WHERE name = 'CSE'")) {
                assertTrue(rs.next());
                assertEquals(1L, rs.getLong(1));
            }
            try (ResultSet rs = st2.executeQuery("SELECT COUNT(*) FROM designation WHERE title = 'Head of Department'")) {
                assertTrue(rs.next());
                assertEquals(1L, rs.getLong(1));
            }
        }
    }

    @Test
    void v14Migration_preservesUsersAndBookingDepartmentSnapshotWhileEmptyingCatalogues(@TempDir Path tempDir) throws Exception {
        String dbFile = tempDir.resolve("campus_booking_v14_upgrade_test").toAbsolutePath().toString().replace("\\", "/");
        String jdbcUrl = "jdbc:h2:file:" + dbFile + ";MODE=PostgreSQL;DB_CLOSE_DELAY=0";

        Flyway preV14 = Flyway.configure()
                .dataSource(jdbcUrl, "sa", "")
                .locations("classpath:db/migration")
                .target("13")
                .load();
        preV14.migrate();

        try (Connection c = DriverManager.getConnection(jdbcUrl, "sa", "");
             Statement st = c.createStatement()) {
            st.executeUpdate("INSERT INTO app_user (email, password_hash, full_name, department, designation, phone, role, is_active, approval_status, profile_completed, password_configured) " +
                    "VALUES ('fac.v14@ksit.edu.in', 'hash', 'Fac V14', 'Computer Science & Engineering', 'Assistant Professor', '9876543210', 'ROLE_FACULTY', TRUE, 'APPROVED', TRUE, TRUE)");
            st.executeUpdate("INSERT INTO department_cell (name, type, is_active) VALUES ('Computer Science & Engineering', 'DEPARTMENT', TRUE)");
            st.executeUpdate("INSERT INTO designation (title, is_active) VALUES ('Assistant Professor', TRUE)");
            st.executeUpdate("INSERT INTO venue (name, type, building, floor, capacity, is_active) VALUES ('Sem Hall 1', 'SEMINAR_HALL', 'New Block', '1st', 120, TRUE)");
            st.executeUpdate("INSERT INTO booking (booking_reference, venue_id, user_id, department_cell_id, title, event_date, start_time, end_time, attendees, status) " +
                    "VALUES ('KSIT-V14-0001', (SELECT id FROM venue LIMIT 1), (SELECT id FROM app_user LIMIT 1), (SELECT id FROM department_cell LIMIT 1), 'Legacy Event', '2026-12-25', '09:00:00', '10:00:00', 50, 'APPROVED')");
        }

        Flyway toV14 = Flyway.configure()
                .dataSource(jdbcUrl, "sa", "")
                .locations("classpath:db/migration")
                .load();
        toV14.migrate();

        try (Connection c2 = DriverManager.getConnection(jdbcUrl, "sa", "");
             Statement st2 = c2.createStatement()) {
            try (ResultSet rs = st2.executeQuery("SELECT COUNT(*) FROM department_cell")) {
                assertTrue(rs.next());
                assertEquals(0L, rs.getLong(1));
            }
            try (ResultSet rs = st2.executeQuery("SELECT COUNT(*) FROM designation")) {
                assertTrue(rs.next());
                assertEquals(0L, rs.getLong(1));
            }
            try (ResultSet rs = st2.executeQuery("SELECT department, designation FROM app_user WHERE email = 'fac.v14@ksit.edu.in'")) {
                assertTrue(rs.next());
                assertEquals("Computer Science & Engineering", rs.getString("department"));
                assertEquals("Assistant Professor", rs.getString("designation"));
            }
            try (ResultSet rs = st2.executeQuery("SELECT department_cell_id, department_name_snapshot, department_type_snapshot FROM booking WHERE booking_reference = 'KSIT-V14-0001'")) {
                assertTrue(rs.next());
                assertNull(rs.getObject("department_cell_id"));
                assertEquals("Computer Science & Engineering", rs.getString("department_name_snapshot"));
                assertEquals("DEPARTMENT", rs.getString("department_type_snapshot"));
            }
        }
    }

    @Test
    void adminReorderDepartmentsAndDesignations_updatesPublicAndAdminOrder() {
        User admin = saveUser("admin.order@ksit.edu.in", "ROLE_ADMIN", "Administration", "System Administrator");

        DepartmentCellRequest d1 = new DepartmentCellRequest();
        d1.setName("Zeta Dept");
        d1.setType(DepartmentType.DEPARTMENT);
        DepartmentCellResponse r1 = departmentCellService.createDepartment(d1, admin);

        DepartmentCellRequest d2 = new DepartmentCellRequest();
        d2.setName("Alpha Dept");
        d2.setType(DepartmentType.DEPARTMENT);
        DepartmentCellResponse r2 = departmentCellService.createDepartment(d2, admin);

        DepartmentCellRequest d3 = new DepartmentCellRequest();
        d3.setName("Middle Dept");
        d3.setType(DepartmentType.DEPARTMENT);
        DepartmentCellResponse r3 = departmentCellService.createDepartment(d3, admin);

        // Reorder to: Middle Dept, Zeta Dept, Alpha Dept
        List<DepartmentCellResponse> reorderedDepts = departmentCellService.reorderDepartments(
                List.of(r3.getId(), r1.getId(), r2.getId()));
        assertEquals(List.of("Middle Dept", "Zeta Dept", "Alpha Dept"),
                reorderedDepts.stream().map(DepartmentCellResponse::getName).toList());
        assertEquals(List.of("Middle Dept", "Zeta Dept", "Alpha Dept"),
                departmentCellService.getAllActiveDepartments().stream().map(DepartmentCellResponse::getName).toList());

        DesignationRequest g1 = new DesignationRequest();
        g1.setTitle("Professor");
        DesignationResponse dr1 = designationService.createDesignation(g1);

        DesignationRequest g2 = new DesignationRequest();
        g2.setTitle("Dean");
        DesignationResponse dr2 = designationService.createDesignation(g2);

        DesignationRequest g3 = new DesignationRequest();
        g3.setTitle("Assistant Professor");
        DesignationResponse dr3 = designationService.createDesignation(g3);

        // Reorder to: Dean, Professor, Assistant Professor
        List<DesignationResponse> reorderedDesigs = designationService.reorderDesignations(
                List.of(dr2.getId(), dr1.getId(), dr3.getId()));
        assertEquals(List.of("Dean", "Professor", "Assistant Professor"),
                reorderedDesigs.stream().map(DesignationResponse::getTitle).toList());
        assertEquals(List.of("Dean", "Professor", "Assistant Professor"),
                designationService.getActiveDesignations().stream().map(DesignationResponse::getTitle).toList());
    }

    private User saveUser(String email, String role, String dept, String desig) {
        User u = new User(email, passwordEncoder.encode("Secret@123"), "Test User", null, dept, desig, "9876543210", role);
        u.setIsActive(true);
        u.setApprovalStatus("APPROVED");
        u.setProfileCompleted(true);
        return userRepository.saveAndFlush(u);
    }
}

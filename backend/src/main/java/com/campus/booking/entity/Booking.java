package com.campus.booking.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "booking")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_reference", nullable = false, unique = true, length = 30)
    private String bookingReference;

    @ManyToOne(fetch = FetchType.EAGER, optional = true)
    @JoinColumn(name = "venue_id", nullable = true)
    private Venue venue;

    @Column(name = "venue_name_snapshot", length = 150)
    private String venueNameSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "venue_type_snapshot", length = 50)
    private VenueType venueTypeSnapshot;

    @Column(name = "venue_location_snapshot", length = 255)
    private String venueLocationSnapshot;

    @Column(name = "venue_capacity_snapshot")
    private Integer venueCapacitySnapshot;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.EAGER, optional = true)
    @JoinColumn(name = "department_cell_id", nullable = true)
    private DepartmentCell departmentCell;

    @Column(name = "department_name_snapshot", length = 150)
    private String departmentNameSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "department_type_snapshot", length = 50)
    private DepartmentType departmentTypeSnapshot;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String purpose;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "whole_day", nullable = false)
    private Boolean wholeDay = false;

    @Column(nullable = false)
    private Integer attendees;

    @Column(name = "equipment_requirements", columnDefinition = "TEXT")
    private String equipmentRequirements;

    @Column(name = "setup_requirements", columnDefinition = "TEXT")
    private String setupRequirements;

    @Column(name = "additional_remarks", columnDefinition = "TEXT")
    private String additionalRemarks;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BookingStatus status = BookingStatus.PENDING;

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_user_id")
    private User approvedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Booking() {
    }

    public Booking(String bookingReference, Venue venue, User user, DepartmentCell departmentCell,
                   String title, String purpose, LocalDate eventDate, LocalTime startTime, LocalTime endTime,
                   Integer attendees, String equipmentRequirements, String setupRequirements, String additionalRemarks) {
        this.bookingReference = bookingReference;
        setVenue(venue);
        this.user = user;
        setDepartmentCell(departmentCell);
        this.title = title;
        this.purpose = purpose;
        this.eventDate = eventDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.attendees = attendees;
        this.equipmentRequirements = equipmentRequirements;
        this.setupRequirements = setupRequirements;
        this.additionalRemarks = additionalRemarks;
        this.status = BookingStatus.PENDING;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (status == null) {
            status = BookingStatus.PENDING;
        }
        syncDepartmentSnapshot();
        syncVenueSnapshot();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        syncDepartmentSnapshot();
        syncVenueSnapshot();
    }

    private void syncVenueSnapshot() {
        if (venue != null) {
            this.venueNameSnapshot = venue.getName();
            this.venueTypeSnapshot = venue.getType();
            this.venueLocationSnapshot = venue.getLocationSummary();
            this.venueCapacitySnapshot = venue.getCapacity();
        }
    }

    private void syncDepartmentSnapshot() {
        if (departmentCell != null) {
            this.departmentNameSnapshot = departmentCell.getName();
            this.departmentTypeSnapshot = departmentCell.getType();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public Boolean getWholeDay() {
        return wholeDay;
    }

    public void setWholeDay(Boolean wholeDay) {
        this.wholeDay = wholeDay != null ? wholeDay : false;
    }

    public void setBookingReference(String bookingReference) {
        this.bookingReference = bookingReference;
    }

    public Venue getVenue() {
        return venue;
    }

    public void setVenue(Venue venue) {
        this.venue = venue;
        if (venue != null) {
            this.venueNameSnapshot = venue.getName();
            this.venueTypeSnapshot = venue.getType();
            this.venueLocationSnapshot = venue.getLocationSummary();
            this.venueCapacitySnapshot = venue.getCapacity();
        }
    }

    public String getVenueNameSnapshot() {
        return venueNameSnapshot;
    }

    public void setVenueNameSnapshot(String venueNameSnapshot) {
        this.venueNameSnapshot = venueNameSnapshot;
    }

    public VenueType getVenueTypeSnapshot() {
        return venueTypeSnapshot;
    }

    public void setVenueTypeSnapshot(VenueType venueTypeSnapshot) {
        this.venueTypeSnapshot = venueTypeSnapshot;
    }

    public String getVenueLocationSnapshot() {
        return venueLocationSnapshot;
    }

    public void setVenueLocationSnapshot(String venueLocationSnapshot) {
        this.venueLocationSnapshot = venueLocationSnapshot;
    }

    public Integer getVenueCapacitySnapshot() {
        return venueCapacitySnapshot;
    }

    public void setVenueCapacitySnapshot(Integer venueCapacitySnapshot) {
        this.venueCapacitySnapshot = venueCapacitySnapshot;
    }

    public String getEffectiveVenueName() {
        return venue != null ? venue.getName() : venueNameSnapshot;
    }

    public VenueType getEffectiveVenueType() {
        return venue != null ? venue.getType() : venueTypeSnapshot;
    }

    public String getEffectiveVenueLocation() {
        return venue != null ? venue.getLocationSummary() : venueLocationSnapshot;
    }

    public Integer getEffectiveVenueCapacity() {
        return venue != null ? venue.getCapacity() : venueCapacitySnapshot;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public DepartmentCell getDepartmentCell() {
        return departmentCell;
    }

    public void setDepartmentCell(DepartmentCell departmentCell) {
        this.departmentCell = departmentCell;
        if (departmentCell != null) {
            this.departmentNameSnapshot = departmentCell.getName();
            this.departmentTypeSnapshot = departmentCell.getType();
        }
    }

    public String getDepartmentNameSnapshot() {
        return departmentNameSnapshot;
    }

    public void setDepartmentNameSnapshot(String departmentNameSnapshot) {
        this.departmentNameSnapshot = departmentNameSnapshot;
    }

    public DepartmentType getDepartmentTypeSnapshot() {
        return departmentTypeSnapshot;
    }

    public void setDepartmentTypeSnapshot(DepartmentType departmentTypeSnapshot) {
        this.departmentTypeSnapshot = departmentTypeSnapshot;
    }

    public String getEffectiveDepartmentName() {
        return departmentCell != null ? departmentCell.getName() : departmentNameSnapshot;
    }

    public DepartmentType getEffectiveDepartmentType() {
        return departmentCell != null ? departmentCell.getType() : departmentTypeSnapshot;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public void setEventDate(LocalDate eventDate) {
        this.eventDate = eventDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public Integer getAttendees() {
        return attendees;
    }

    public void setAttendees(Integer attendees) {
        this.attendees = attendees;
    }

    public String getEquipmentRequirements() {
        return equipmentRequirements;
    }

    public void setEquipmentRequirements(String equipmentRequirements) {
        this.equipmentRequirements = equipmentRequirements;
    }

    public String getSetupRequirements() {
        return setupRequirements;
    }

    public void setSetupRequirements(String setupRequirements) {
        this.setupRequirements = setupRequirements;
    }

    public String getAdditionalRemarks() {
        return additionalRemarks;
    }

    public void setAdditionalRemarks(String additionalRemarks) {
        this.additionalRemarks = additionalRemarks;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public void setStatus(BookingStatus status) {
        this.status = status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }

    public User getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(User approvedBy) {
        this.approvedBy = approvedBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}

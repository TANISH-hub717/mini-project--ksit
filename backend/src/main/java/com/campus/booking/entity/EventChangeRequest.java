package com.campus.booking.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "event_change_request")
public class EventChangeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "requested_by_user_id", nullable = false)
    private User requestedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 40)
    private ChangeRequestType requestType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ChangeRequestStatus status = ChangeRequestStatus.PENDING;

    @ManyToOne(fetch = FetchType.EAGER, optional = true)
    @JoinColumn(name = "current_venue_id", nullable = true)
    private Venue currentVenue;

    @Column(name = "current_venue_name_snapshot", length = 150)
    private String currentVenueNameSnapshot;

    @Column(name = "current_event_date", nullable = false)
    private LocalDate currentEventDate;

    @Column(name = "current_start_time", nullable = false)
    private LocalTime currentStartTime;

    @Column(name = "current_end_time", nullable = false)
    private LocalTime currentEndTime;

    @Column(name = "current_attendees", nullable = false)
    private Integer currentAttendees;

    @Column(name = "current_whole_day", nullable = false)
    private Boolean currentWholeDay = false;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "proposed_venue_id")
    private Venue proposedVenue;

    @Column(name = "proposed_venue_name_snapshot", length = 150)
    private String proposedVenueNameSnapshot;

    @Column(name = "proposed_venue_capacity_snapshot")
    private Integer proposedVenueCapacitySnapshot;

    @Column(name = "proposed_event_date")
    private LocalDate proposedEventDate;

    @Column(name = "proposed_start_time")
    private LocalTime proposedStartTime;

    @Column(name = "proposed_end_time")
    private LocalTime proposedEndTime;

    @Column(name = "proposed_attendees")
    private Integer proposedAttendees;

    @Column(name = "proposed_whole_day", nullable = false)
    private Boolean proposedWholeDay = false;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "reviewed_by_user_id")
    private User reviewedBy;

    @Column(name = "review_remarks", columnDefinition = "TEXT")
    private String reviewRemarks;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (status == null) {
            status = ChangeRequestStatus.PENDING;
        }
        syncVenueSnapshots();
    }

    @PreUpdate
    protected void onUpdate() {
        syncVenueSnapshots();
    }

    private void syncVenueSnapshots() {
        if (currentVenue != null) {
            this.currentVenueNameSnapshot = currentVenue.getName();
        }
        if (proposedVenue != null) {
            this.proposedVenueNameSnapshot = proposedVenue.getName();
            this.proposedVenueCapacitySnapshot = proposedVenue.getCapacity();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Booking getBooking() { return booking; }
    public void setBooking(Booking booking) { this.booking = booking; }

    public User getRequestedBy() { return requestedBy; }
    public void setRequestedBy(User requestedBy) { this.requestedBy = requestedBy; }

    public ChangeRequestType getRequestType() { return requestType; }
    public void setRequestType(ChangeRequestType requestType) { this.requestType = requestType; }

    public ChangeRequestStatus getStatus() { return status; }
    public void setStatus(ChangeRequestStatus status) { this.status = status; }

    public Venue getCurrentVenue() { return currentVenue; }
    public void setCurrentVenue(Venue currentVenue) {
        this.currentVenue = currentVenue;
        if (currentVenue != null) {
            this.currentVenueNameSnapshot = currentVenue.getName();
        }
    }

    public String getCurrentVenueNameSnapshot() { return currentVenueNameSnapshot; }
    public void setCurrentVenueNameSnapshot(String currentVenueNameSnapshot) { this.currentVenueNameSnapshot = currentVenueNameSnapshot; }
    public String getEffectiveCurrentVenueName() {
        return currentVenue != null ? currentVenue.getName() : currentVenueNameSnapshot;
    }

    public LocalDate getCurrentEventDate() { return currentEventDate; }
    public void setCurrentEventDate(LocalDate currentEventDate) { this.currentEventDate = currentEventDate; }

    public LocalTime getCurrentStartTime() { return currentStartTime; }
    public void setCurrentStartTime(LocalTime currentStartTime) { this.currentStartTime = currentStartTime; }

    public LocalTime getCurrentEndTime() { return currentEndTime; }
    public void setCurrentEndTime(LocalTime currentEndTime) { this.currentEndTime = currentEndTime; }

    public Integer getCurrentAttendees() { return currentAttendees; }
    public void setCurrentAttendees(Integer currentAttendees) { this.currentAttendees = currentAttendees; }

    public Boolean getCurrentWholeDay() { return currentWholeDay; }
    public void setCurrentWholeDay(Boolean currentWholeDay) { this.currentWholeDay = Boolean.TRUE.equals(currentWholeDay); }

    public Venue getProposedVenue() { return proposedVenue; }
    public void setProposedVenue(Venue proposedVenue) {
        this.proposedVenue = proposedVenue;
        if (proposedVenue != null) {
            this.proposedVenueNameSnapshot = proposedVenue.getName();
            this.proposedVenueCapacitySnapshot = proposedVenue.getCapacity();
        }
    }

    public String getProposedVenueNameSnapshot() { return proposedVenueNameSnapshot; }
    public void setProposedVenueNameSnapshot(String proposedVenueNameSnapshot) { this.proposedVenueNameSnapshot = proposedVenueNameSnapshot; }
    public Integer getProposedVenueCapacitySnapshot() { return proposedVenueCapacitySnapshot; }
    public void setProposedVenueCapacitySnapshot(Integer proposedVenueCapacitySnapshot) { this.proposedVenueCapacitySnapshot = proposedVenueCapacitySnapshot; }
    public String getEffectiveProposedVenueName() {
        return proposedVenue != null ? proposedVenue.getName() : proposedVenueNameSnapshot;
    }
    public Integer getEffectiveProposedVenueCapacity() {
        return proposedVenue != null ? proposedVenue.getCapacity() : proposedVenueCapacitySnapshot;
    }

    public LocalDate getProposedEventDate() { return proposedEventDate; }
    public void setProposedEventDate(LocalDate proposedEventDate) { this.proposedEventDate = proposedEventDate; }

    public LocalTime getProposedStartTime() { return proposedStartTime; }
    public void setProposedStartTime(LocalTime proposedStartTime) { this.proposedStartTime = proposedStartTime; }

    public LocalTime getProposedEndTime() { return proposedEndTime; }
    public void setProposedEndTime(LocalTime proposedEndTime) { this.proposedEndTime = proposedEndTime; }

    public Integer getProposedAttendees() { return proposedAttendees; }
    public void setProposedAttendees(Integer proposedAttendees) { this.proposedAttendees = proposedAttendees; }

    public Boolean getProposedWholeDay() { return proposedWholeDay; }
    public void setProposedWholeDay(Boolean proposedWholeDay) { this.proposedWholeDay = Boolean.TRUE.equals(proposedWholeDay); }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }

    public User getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(User reviewedBy) { this.reviewedBy = reviewedBy; }

    public String getReviewRemarks() { return reviewRemarks; }
    public void setReviewRemarks(String reviewRemarks) { this.reviewRemarks = reviewRemarks; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
}

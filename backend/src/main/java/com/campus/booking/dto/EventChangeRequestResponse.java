package com.campus.booking.dto;

import com.campus.booking.entity.BookingStatus;
import com.campus.booking.entity.ChangeRequestStatus;
import com.campus.booking.entity.ChangeRequestType;
import com.campus.booking.entity.EventChangeRequest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public class EventChangeRequestResponse {

    private Long id;
    private Long bookingId;
    private String bookingReference;
    private String eventTitle;
    private BookingStatus bookingStatus;
    private String departmentName;

    private Long requestedById;
    private String requestedByName;
    private String requestedByEmail;

    private ChangeRequestType requestType;
    private ChangeRequestStatus status;

    private Long currentVenueId;
    private String currentVenueName;
    private LocalDate currentEventDate;
    private LocalTime currentStartTime;
    private LocalTime currentEndTime;
    private Integer currentAttendees;
    private Boolean currentWholeDay;

    private Long proposedVenueId;
    private String proposedVenueName;
    private Integer proposedVenueCapacity;
    private LocalDate proposedEventDate;
    private LocalTime proposedStartTime;
    private LocalTime proposedEndTime;
    private Integer proposedAttendees;
    private Boolean proposedWholeDay;

    private String reason;
    private String remarks;

    private String reviewedByName;
    private String reviewRemarks;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;

    private Boolean proposedSlotAvailable;
    private String availabilityMessage;

    public static EventChangeRequestResponse fromEntity(EventChangeRequest r) {
        if (r == null) return null;
        EventChangeRequestResponse dto = new EventChangeRequestResponse();
        dto.setId(r.getId());
        if (r.getBooking() != null) {
            dto.setBookingId(r.getBooking().getId());
            dto.setBookingReference(r.getBooking().getBookingReference());
            dto.setEventTitle(r.getBooking().getTitle());
            dto.setBookingStatus(r.getBooking().getStatus());
            if (r.getBooking().getDepartmentCell() != null) {
                dto.setDepartmentName(r.getBooking().getDepartmentCell().getName());
            }
        }
        if (r.getRequestedBy() != null) {
            dto.setRequestedById(r.getRequestedBy().getId());
            dto.setRequestedByName(r.getRequestedBy().getFullName());
            dto.setRequestedByEmail(r.getRequestedBy().getEmail());
        }
        dto.setRequestType(r.getRequestType());
        dto.setStatus(r.getStatus());

        if (r.getCurrentVenue() != null) {
            dto.setCurrentVenueId(r.getCurrentVenue().getId());
            dto.setCurrentVenueName(r.getCurrentVenue().getName());
        }
        dto.setCurrentEventDate(r.getCurrentEventDate());
        dto.setCurrentStartTime(r.getCurrentStartTime());
        dto.setCurrentEndTime(r.getCurrentEndTime());
        dto.setCurrentAttendees(r.getCurrentAttendees());
        dto.setCurrentWholeDay(Boolean.TRUE.equals(r.getCurrentWholeDay()));

        if (r.getProposedVenue() != null) {
            dto.setProposedVenueId(r.getProposedVenue().getId());
            dto.setProposedVenueName(r.getProposedVenue().getName());
            dto.setProposedVenueCapacity(r.getProposedVenue().getCapacity());
        }
        dto.setProposedEventDate(r.getProposedEventDate());
        dto.setProposedStartTime(r.getProposedStartTime());
        dto.setProposedEndTime(r.getProposedEndTime());
        dto.setProposedAttendees(r.getProposedAttendees());
        dto.setProposedWholeDay(Boolean.TRUE.equals(r.getProposedWholeDay()));

        dto.setReason(r.getReason());
        dto.setRemarks(r.getRemarks());
        if (r.getReviewedBy() != null) {
            dto.setReviewedByName(r.getReviewedBy().getFullName());
        }
        dto.setReviewRemarks(r.getReviewRemarks());
        dto.setCreatedAt(r.getCreatedAt());
        dto.setReviewedAt(r.getReviewedAt());
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getBookingId() { return bookingId; }
    public void setBookingId(Long bookingId) { this.bookingId = bookingId; }
    public String getBookingReference() { return bookingReference; }
    public void setBookingReference(String bookingReference) { this.bookingReference = bookingReference; }
    public String getEventTitle() { return eventTitle; }
    public void setEventTitle(String eventTitle) { this.eventTitle = eventTitle; }
    public BookingStatus getBookingStatus() { return bookingStatus; }
    public void setBookingStatus(BookingStatus bookingStatus) { this.bookingStatus = bookingStatus; }
    public String getDepartmentName() { return departmentName; }
    public void setDepartmentName(String departmentName) { this.departmentName = departmentName; }
    public Long getRequestedById() { return requestedById; }
    public void setRequestedById(Long requestedById) { this.requestedById = requestedById; }
    public String getRequestedByName() { return requestedByName; }
    public void setRequestedByName(String requestedByName) { this.requestedByName = requestedByName; }
    public String getRequestedByEmail() { return requestedByEmail; }
    public void setRequestedByEmail(String requestedByEmail) { this.requestedByEmail = requestedByEmail; }
    public ChangeRequestType getRequestType() { return requestType; }
    public void setRequestType(ChangeRequestType requestType) { this.requestType = requestType; }
    public ChangeRequestStatus getStatus() { return status; }
    public void setStatus(ChangeRequestStatus status) { this.status = status; }
    public Long getCurrentVenueId() { return currentVenueId; }
    public void setCurrentVenueId(Long currentVenueId) { this.currentVenueId = currentVenueId; }
    public String getCurrentVenueName() { return currentVenueName; }
    public void setCurrentVenueName(String currentVenueName) { this.currentVenueName = currentVenueName; }
    public LocalDate getCurrentEventDate() { return currentEventDate; }
    public void setCurrentEventDate(LocalDate currentEventDate) { this.currentEventDate = currentEventDate; }
    public LocalTime getCurrentStartTime() { return currentStartTime; }
    public void setCurrentStartTime(LocalTime currentStartTime) { this.currentStartTime = currentStartTime; }
    public LocalTime getCurrentEndTime() { return currentEndTime; }
    public void setCurrentEndTime(LocalTime currentEndTime) { this.currentEndTime = currentEndTime; }
    public Integer getCurrentAttendees() { return currentAttendees; }
    public void setCurrentAttendees(Integer currentAttendees) { this.currentAttendees = currentAttendees; }
    public Boolean getCurrentWholeDay() { return currentWholeDay; }
    public void setCurrentWholeDay(Boolean currentWholeDay) { this.currentWholeDay = currentWholeDay; }
    public Long getProposedVenueId() { return proposedVenueId; }
    public void setProposedVenueId(Long proposedVenueId) { this.proposedVenueId = proposedVenueId; }
    public String getProposedVenueName() { return proposedVenueName; }
    public void setProposedVenueName(String proposedVenueName) { this.proposedVenueName = proposedVenueName; }
    public Integer getProposedVenueCapacity() { return proposedVenueCapacity; }
    public void setProposedVenueCapacity(Integer proposedVenueCapacity) { this.proposedVenueCapacity = proposedVenueCapacity; }
    public LocalDate getProposedEventDate() { return proposedEventDate; }
    public void setProposedEventDate(LocalDate proposedEventDate) { this.proposedEventDate = proposedEventDate; }
    public LocalTime getProposedStartTime() { return proposedStartTime; }
    public void setProposedStartTime(LocalTime proposedStartTime) { this.proposedStartTime = proposedStartTime; }
    public LocalTime getProposedEndTime() { return proposedEndTime; }
    public void setProposedEndTime(LocalTime proposedEndTime) { this.proposedEndTime = proposedEndTime; }
    public Integer getProposedAttendees() { return proposedAttendees; }
    public void setProposedAttendees(Integer proposedAttendees) { this.proposedAttendees = proposedAttendees; }
    public Boolean getProposedWholeDay() { return proposedWholeDay; }
    public void setProposedWholeDay(Boolean proposedWholeDay) { this.proposedWholeDay = proposedWholeDay; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }
    public String getReviewedByName() { return reviewedByName; }
    public void setReviewedByName(String reviewedByName) { this.reviewedByName = reviewedByName; }
    public String getReviewRemarks() { return reviewRemarks; }
    public void setReviewRemarks(String reviewRemarks) { this.reviewRemarks = reviewRemarks; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
    public Boolean getProposedSlotAvailable() { return proposedSlotAvailable; }
    public void setProposedSlotAvailable(Boolean proposedSlotAvailable) { this.proposedSlotAvailable = proposedSlotAvailable; }
    public String getAvailabilityMessage() { return availabilityMessage; }
    public void setAvailabilityMessage(String availabilityMessage) { this.availabilityMessage = availabilityMessage; }
}

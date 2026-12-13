package com.campus.booking.dto;

import com.campus.booking.entity.EventHistory;
import java.time.LocalDateTime;

public class EventHistoryResponse {

    private Long id;
    private Long bookingId;
    private String bookingReference;
    private String eventTitle;
    private String actionType;
    private String previousValue;
    private String newValue;
    private String actorName;
    private String actorRole;
    private String reason;
    private LocalDateTime createdAt;

    public static EventHistoryResponse fromEntity(EventHistory h) {
        if (h == null) return null;
        EventHistoryResponse dto = new EventHistoryResponse();
        dto.id = h.getId();
        if (h.getBooking() != null) {
            dto.bookingId = h.getBooking().getId();
            dto.bookingReference = h.getBooking().getBookingReference();
            dto.eventTitle = h.getBooking().getTitle();
        }
        dto.actionType = h.getActionType();
        dto.previousValue = h.getPreviousValue();
        dto.newValue = h.getNewValue();
        dto.actorName = h.getActorName();
        dto.actorRole = h.getActorRole();
        dto.reason = h.getReason();
        dto.createdAt = h.getCreatedAt();
        return dto;
    }

    public Long getId() { return id; }
    public Long getBookingId() { return bookingId; }
    public String getBookingReference() { return bookingReference; }
    public String getEventTitle() { return eventTitle; }
    public String getActionType() { return actionType; }
    public String getPreviousValue() { return previousValue; }
    public String getNewValue() { return newValue; }
    public String getActorName() { return actorName; }
    public String getActorRole() { return actorRole; }
    public String getReason() { return reason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

package com.campus.booking.dto;

import com.campus.booking.entity.Notification;
import java.time.LocalDateTime;

public class NotificationResponse {

    private Long id;
    private Long bookingId;
    private String bookingReference;
    private String eventTitle;
    private String title;
    private String message;
    private String notificationType;
    private Boolean isRead;
    private LocalDateTime createdAt;
    private LocalDateTime readAt;

    public static NotificationResponse fromEntity(Notification n) {
        if (n == null) return null;
        NotificationResponse dto = new NotificationResponse();
        dto.id = n.getId();
        if (n.getBooking() != null) {
            dto.bookingId = n.getBooking().getId();
            dto.bookingReference = n.getBooking().getBookingReference();
            dto.eventTitle = n.getBooking().getTitle();
        }
        dto.title = n.getTitle();
        dto.message = n.getMessage();
        dto.notificationType = n.getNotificationType();
        dto.isRead = n.getIsRead();
        dto.createdAt = n.getCreatedAt();
        dto.readAt = n.getReadAt();
        return dto;
    }

    public Long getId() { return id; }
    public Long getBookingId() { return bookingId; }
    public String getBookingReference() { return bookingReference; }
    public String getEventTitle() { return eventTitle; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getNotificationType() { return notificationType; }
    public Boolean getIsRead() { return isRead; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getReadAt() { return readAt; }
}

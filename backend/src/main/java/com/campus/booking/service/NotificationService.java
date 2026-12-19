package com.campus.booking.service;

import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.dto.NotificationResponse;
import com.campus.booking.entity.Booking;
import com.campus.booking.entity.Notification;
import com.campus.booking.entity.User;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.NotificationRepository;
import com.campus.booking.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@SuppressWarnings("null")
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter DISPLAY_DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DISPLAY_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DISPLAY_TIMESTAMP_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final String frontendUrl;

    @Autowired
    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               EmailService emailService,
                               @Value("${app.frontend.url:http://localhost:5173}") String frontendUrl) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.frontendUrl = normalizeBaseUrl(frontendUrl);
    }

    @Transactional
    public void notifyUser(User recipient, Booking booking, String title, String message, String notificationType) {
        if (recipient == null) return;
        Notification n = new Notification(recipient, booking, title, message, notificationType);
        notificationRepository.save(n);

        NotificationEmailPayload payload = buildEmailPayload(recipient, false, booking, title, message, notificationType);
        dispatchEmailAfterCommit(payload);
    }

    @Transactional
    public void notifyAdmins(Booking booking, String title, String message, String notificationType) {
        List<User> admins = userRepository.findByRoleAndIsActiveTrue("ROLE_ADMIN");
        for (User admin : admins) {
            notificationRepository.save(new Notification(admin, booking, title, message, notificationType));
            NotificationEmailPayload payload = buildEmailPayload(admin, true, booking, title, message, notificationType);
            dispatchEmailAfterCommit(payload);
        }
    }

    @Transactional
    public void notifyAdminsOfFacultyRegistration(User faculty, String registrationMethod) {
        if (faculty == null) return;
        String notifTitle = "New Faculty Registration — Approval Required";
        String dept = trimToNull(faculty.getDepartment());
        String desig = trimToNull(faculty.getDesignation());
        String staffId = trimToNull(faculty.getStaffId());
        String method = trimToNull(registrationMethod) != null ? registrationMethod.trim() : "Email & Password";
        String submittedAt = LocalDateTime.now().format(DISPLAY_TIMESTAMP_FMT);

        String inAppMessage = faculty.getFullName() + " (" + faculty.getEmail() + ") registered via "
                + method
                + (dept != null ? " under " + dept : "")
                + (desig != null ? " (" + desig + ")" : "")
                + " and is awaiting administrator approval.";
        String emailIntro = "A new faculty member has submitted a registration request. Please review the information below and take the appropriate action.";

        List<User> admins = userRepository.findByRoleAndIsActiveTrue("ROLE_ADMIN");
        for (User admin : admins) {
            notificationRepository.save(new Notification(admin, null, notifTitle, inAppMessage, "FACULTY_REGISTRATION_PENDING"));
            NotificationEmailPayload payload = new NotificationEmailPayload(
                    admin.getEmail(),
                    admin.getFullName(),
                    true,
                    "FACULTY_REGISTRATION_PENDING",
                    notifTitle,
                    emailIntro,
                    null,
                    null,
                    null,
                    "Pending Approval",
                    null,
                    null,
                    null,
                    null,
                    dept,
                    trimToNull(faculty.getFullName()),
                    trimToNull(faculty.getEmail()),
                    null,
                    null,
                    frontendUrl + "/admin/faculty",
                    desig,
                    staffId,
                    method,
                    submittedAt
            );
            dispatchEmailAfterCommit(payload);
        }
    }

    @Transactional
    public void notifyFacultyOfAccountDecision(User faculty, boolean approved, String reason) {
        if (faculty == null) return;
        String notificationType = approved ? "FACULTY_REGISTRATION_APPROVED" : "FACULTY_REGISTRATION_REJECTED";
        String title = approved
                ? "Faculty Account Approved — Welcome to KSIT Portal"
                : "Faculty Registration Declined";
        String message = approved
                ? "Your KSIT Campus Venue Booking faculty account (" + faculty.getEmail()
                        + ") has been approved by the administrator. You can now sign in and book campus venues."
                : "Your KSIT Campus Venue Booking faculty registration (" + faculty.getEmail()
                        + ") was declined by the administrator."
                        + (reason != null && !reason.isBlank() ? " Reason: " + reason.trim() : "");

        notificationRepository.save(new Notification(faculty, null, title, message, notificationType));

        String dept = (faculty.getDepartment() != null && !faculty.getDepartment().isBlank())
                ? faculty.getDepartment()
                : "Not specified";
        NotificationEmailPayload payload = new NotificationEmailPayload(
                faculty.getEmail(),
                faculty.getFullName(),
                false,
                notificationType,
                title,
                message,
                null,
                null,
                null,
                approved ? "APPROVED & ACTIVE" : "DECLINED",
                null,
                null,
                null,
                null,
                dept,
                faculty.getFullName(),
                faculty.getEmail(),
                null,
                reason != null && !reason.isBlank() ? "Remarks: " + reason.trim() : null,
                frontendUrl + "/login"
        );
        dispatchEmailAfterCommit(payload);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getMyNotifications(User currentUser) {
        return notificationRepository.findTop50ByRecipientIdOrderByCreatedAtDescIdDesc(currentUser.getId())
                .stream()
                .map(NotificationResponse::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(User currentUser) {
        return notificationRepository.countByRecipientIdAndIsReadFalse(currentUser.getId());
    }

    @Transactional
    public NotificationResponse markAsRead(Long notificationId, User currentUser) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with ID: " + notificationId));

        if (!notification.getRecipient().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("You do not have permission to access this notification");
        }

        if (!Boolean.TRUE.equals(notification.getIsRead())) {
            notification.setIsRead(true);
            notification.setReadAt(LocalDateTime.now());
            notification = notificationRepository.save(notification);
        }
        return NotificationResponse.fromEntity(notification);
    }

    @Transactional
    public int markAllAsRead(User currentUser) {
        return notificationRepository.markAllAsRead(currentUser.getId(), LocalDateTime.now());
    }

    private NotificationEmailPayload buildEmailPayload(User recipient,
                                                     boolean recipientIsAdmin,
                                                     Booking booking,
                                                     String title,
                                                     String message,
                                                     String notificationType) {
        Long bookingId = booking != null ? booking.getId() : null;
        String bookingReference = booking != null ? booking.getBookingReference() : null;
        String eventTitle = booking != null ? booking.getTitle() : null;
        String bookingStatus = booking != null && booking.getStatus() != null ? booking.getStatus().name() : null;
        String venueName = booking != null && booking.getVenue() != null ? booking.getVenue().getName() : null;
        String venueType = booking != null && booking.getVenue() != null && booking.getVenue().getType() != null
                ? booking.getVenue().getType().name().replace("_", " ")
                : null;
        String eventDate = booking != null && booking.getEventDate() != null
                ? booking.getEventDate().format(DISPLAY_DATE_FMT)
                : null;
        String slotText = formatSlot(booking);
        String departmentName = booking != null && booking.getDepartmentCell() != null ? booking.getDepartmentCell().getName() : null;
        String organizerName = booking != null && booking.getUser() != null ? booking.getUser().getFullName() : null;
        String organizerEmail = booking != null && booking.getUser() != null ? booking.getUser().getEmail() : null;
        Integer attendees = booking != null ? booking.getAttendees() : null;
        String purpose = booking != null ? booking.getPurpose() : null;
        String actionUrl = buildActionUrl(recipientIsAdmin, notificationType, bookingId);

        return new NotificationEmailPayload(
                recipient.getEmail(),
                recipient.getFullName(),
                recipientIsAdmin,
                notificationType,
                title,
                message,
                bookingId,
                bookingReference,
                eventTitle,
                bookingStatus,
                venueName,
                venueType,
                eventDate,
                slotText,
                departmentName,
                organizerName,
                organizerEmail,
                attendees,
                purpose,
                actionUrl
        );
    }

    private String buildActionUrl(boolean recipientIsAdmin, String notificationType, Long bookingId) {
        if (recipientIsAdmin) {
            if (notificationType != null && notificationType.contains("REQUESTED")) {
                return frontendUrl + "/admin/change-requests";
            }
            return frontendUrl + "/admin/requests";
        }
        if (bookingId != null) {
            return frontendUrl + "/bookings?bookingId=" + bookingId;
        }
        return frontendUrl + "/bookings";
    }

    private String formatSlot(Booking booking) {
        if (booking == null) return null;
        if (Boolean.TRUE.equals(booking.getWholeDay())) {
            return "Whole Day (00:00 - 23:59)";
        }
        if (booking.getStartTime() != null && booking.getEndTime() != null) {
            return booking.getStartTime().format(DISPLAY_TIME_FMT) + " - " + booking.getEndTime().format(DISPLAY_TIME_FMT);
        }
        return null;
    }

    private void dispatchEmailAfterCommit(NotificationEmailPayload payload) {
        if (payload == null || payload.recipientEmail() == null || payload.recipientEmail().isBlank()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safelySendEmail(payload);
                }
            });
        } else {
            safelySendEmail(payload);
        }
    }

    private void safelySendEmail(NotificationEmailPayload payload) {
        try {
            emailService.sendPortalNotificationEmail(payload);
        } catch (Exception ex) {
            log.warn("Notification email dispatch threw exception for recipient {}: {}",
                    payload.recipientEmail(), ex.getMessage());
        }
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) return "http://localhost:5173";
        String trimmed = raw.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}

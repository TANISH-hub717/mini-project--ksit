package com.campus.booking.service;

import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.dto.NotificationResponse;
import com.campus.booking.entity.Booking;
import com.campus.booking.entity.ChangeRequestStatus;
import com.campus.booking.entity.ChangeRequestType;
import com.campus.booking.entity.EventChangeRequest;
import com.campus.booking.entity.EventHistory;
import com.campus.booking.entity.Notification;
import com.campus.booking.entity.User;
import com.campus.booking.entity.Venue;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.EventChangeRequestRepository;
import com.campus.booking.repository.EventHistoryRepository;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter DISPLAY_DATE_FMT = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DISPLAY_TIME_FMT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DISPLAY_TIMESTAMP_FMT = DateTimeFormatter.ofPattern("d MMMM yyyy, hh:mm a", Locale.ENGLISH);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final EventChangeRequestRepository changeRequestRepository;
    private final EventHistoryRepository eventHistoryRepository;
    private final String frontendUrl;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               EmailService emailService,
                               String frontendUrl) {
        this(notificationRepository, userRepository, emailService, null, null, frontendUrl);
    }

    @Autowired
    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               EmailService emailService,
                               EventChangeRequestRepository changeRequestRepository,
                               EventHistoryRepository eventHistoryRepository,
                               @Value("${app.frontend.url:http://localhost:5173}") String frontendUrl) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.changeRequestRepository = changeRequestRepository;
        this.eventHistoryRepository = eventHistoryRepository;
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
        String emailIntro = "A new faculty member has submitted a registration request for the KSIT Campus Venue Booking System. Please review the details below and take the appropriate action.";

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
                    submittedAt,
                    null,
                    null,
                    null
            );
            dispatchEmailAfterCommit(payload);
        }
    }

    @Transactional
    public void notifyFacultyOfAccountDecision(User faculty, boolean approved, String reason) {
        if (faculty == null) return;
        String notificationType = approved ? "FACULTY_REGISTRATION_APPROVED" : "FACULTY_REGISTRATION_REJECTED";
        String cleanReason = trimToNull(reason);
        String title = approved
                ? "Faculty Account Approved — Welcome to KSIT Campus Venue Booking System"
                : "Faculty Registration Declined — KSIT Campus Venue Booking System";
        String message = approved
                ? "Your faculty account (" + faculty.getEmail()
                        + ") has been approved for the KSIT Campus Venue Booking System. You can now sign in and reserve campus venues."
                : "Your faculty registration (" + faculty.getEmail()
                        + ") for the KSIT Campus Venue Booking System was declined by the administrator."
                        + (cleanReason != null ? " Reason: " + cleanReason : "");

        notificationRepository.save(new Notification(faculty, null, title, message, notificationType));

        String dept = trimToNull(faculty.getDepartment()) != null ? faculty.getDepartment().trim() : "Not specified";
        String emailMessage = approved
                ? "Your faculty account (" + faculty.getEmail()
                        + ") has been approved by the administrator for the KSIT Campus Venue Booking System. You may now sign in to check venue availability and submit booking requests."
                : "Your faculty registration request (" + faculty.getEmail()
                        + ") for the KSIT Campus Venue Booking System has been declined by the administrator.";

        NotificationEmailPayload payload = new NotificationEmailPayload(
                faculty.getEmail(),
                faculty.getFullName(),
                false,
                notificationType,
                title,
                emailMessage,
                null,
                null,
                null,
                approved ? "APPROVED & ACTIVE" : "DECLINED",
                null,
                null,
                null,
                null,
                dept,
                trimToNull(faculty.getFullName()),
                trimToNull(faculty.getEmail()),
                null,
                null,
                frontendUrl + "/login",
                trimToNull(faculty.getDesignation()),
                trimToNull(faculty.getStaffId()),
                null,
                null,
                cleanReason,
                null,
                null
        );
        dispatchEmailAfterCommit(payload);
    }

    @Transactional
    public void notifyAdminRoleTransfer(User formerAdmin, User newAdmin, boolean createdNewAccount) {
        if (formerAdmin == null || newAdmin == null) return;

        String transferredAt = LocalDateTime.now().format(DISPLAY_TIMESTAMP_FMT);
        String newAdminDept = trimToNull(newAdmin.getDepartment()) != null ? newAdmin.getDepartment().trim() : "Administration";
        String newAdminDesig = trimToNull(newAdmin.getDesignation()) != null ? newAdmin.getDesignation().trim() : "System Administrator";

        String inTitle = "System Administrator Role Assigned";
        String inMessage = "System Administrator privileges for the KSIT Campus Venue Booking System have been transferred to your account ("
                + newAdmin.getEmail() + ") by " + formerAdmin.getFullName() + " (" + formerAdmin.getEmail() + ")."
                + (createdNewAccount
                        ? " A new administrator account has been provisioned; sign in using the temporary credentials shared by the outgoing administrator and update your password immediately via Account Profile."
                        : " Your existing account has been elevated to System Administrator.");

        notificationRepository.save(new Notification(newAdmin, null, inTitle, inMessage, "ADMIN_ROLE_TRANSFERRED_IN"));
        NotificationEmailPayload inPayload = new NotificationEmailPayload(
                newAdmin.getEmail(),
                newAdmin.getFullName(),
                true,
                "ADMIN_ROLE_TRANSFERRED_IN",
                inTitle,
                inMessage,
                null,
                null,
                null,
                "ROLE_ADMIN • ACTIVE",
                null,
                null,
                null,
                null,
                newAdminDept,
                newAdmin.getFullName(),
                newAdmin.getEmail(),
                null,
                null,
                frontendUrl + "/admin",
                newAdminDesig,
                trimToNull(newAdmin.getStaffId()),
                null,
                transferredAt,
                null,
                "Faculty / New Account",
                "System Administrator (ROLE_ADMIN)"
        );
        dispatchEmailAfterCommit(inPayload);

        String outTitle = "Administrator Role Transfer Confirmed";
        String outMessage = "You have transferred the System Administrator role to " + newAdmin.getFullName()
                + " (" + newAdmin.getEmail() + ") on " + transferredAt
                + ". Your account now has approved Faculty Portal access.";

        notificationRepository.save(new Notification(formerAdmin, null, outTitle, outMessage, "ADMIN_ROLE_TRANSFERRED_OUT"));
        NotificationEmailPayload outPayload = new NotificationEmailPayload(
                formerAdmin.getEmail(),
                formerAdmin.getFullName(),
                false,
                "ADMIN_ROLE_TRANSFERRED_OUT",
                outTitle,
                outMessage,
                null,
                null,
                null,
                "ROLE_FACULTY • APPROVED",
                null,
                null,
                null,
                null,
                trimToNull(formerAdmin.getDepartment()) != null ? formerAdmin.getDepartment().trim() : "Administration",
                newAdmin.getFullName(),
                newAdmin.getEmail(),
                null,
                null,
                frontendUrl + "/dashboard",
                trimToNull(formerAdmin.getDesignation()) != null ? formerAdmin.getDesignation().trim() : "Faculty Member",
                trimToNull(formerAdmin.getStaffId()),
                null,
                transferredAt,
                null,
                "System Administrator (ROLE_ADMIN)",
                "Faculty Member (ROLE_FACULTY)"
        );
        dispatchEmailAfterCommit(outPayload);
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
        String venueName = booking != null ? booking.getEffectiveVenueName() : null;
        String venueType = booking != null && booking.getEffectiveVenueType() != null
                ? booking.getEffectiveVenueType().name().replace("_", " ")
                : null;
        String eventDate = booking != null && booking.getEventDate() != null
                ? booking.getEventDate().format(DISPLAY_DATE_FMT)
                : null;
        String slotText = formatSlot(booking);
        String departmentName = booking != null ? booking.getEffectiveDepartmentName() : null;
        String organizerName = booking != null && booking.getUser() != null ? booking.getUser().getFullName() : null;
        String organizerEmail = booking != null && booking.getUser() != null ? booking.getUser().getEmail() : null;
        Integer attendees = booking != null ? booking.getAttendees() : null;
        String purpose = booking != null ? booking.getPurpose() : null;
        String actionUrl = buildActionUrl(recipientIsAdmin, notificationType, bookingId);

        String reasonText = extractReasonText(booking, notificationType, message);
        String previousScheduleSummary = null;
        String updatedScheduleSummary = null;

        if (bookingId != null && isChangeRequestNotification(notificationType)) {
            previousScheduleSummary = formatBookingSchedule(
                    booking.getVenue(),
                    booking.getEventDate(),
                    booking.getStartTime(),
                    booking.getEndTime(),
                    booking.getAttendees(),
                    Boolean.TRUE.equals(booking.getWholeDay())
            );

            EventChangeRequest pendingRequest = findLatestPendingChangeRequest(bookingId, notificationType);
            if (pendingRequest != null) {
                if (trimToNull(pendingRequest.getReason()) != null) {
                    reasonText = pendingRequest.getReason().trim();
                }
                if (pendingRequest.getRequestType() == ChangeRequestType.CANCELLATION) {
                    updatedScheduleSummary = "Full Event Cancellation Requested";
                } else {
                    updatedScheduleSummary = formatBookingSchedule(
                            pendingRequest.getProposedVenue(),
                            pendingRequest.getProposedEventDate(),
                            pendingRequest.getProposedStartTime(),
                            pendingRequest.getProposedEndTime(),
                            pendingRequest.getProposedAttendees(),
                            Boolean.TRUE.equals(pendingRequest.getProposedWholeDay())
                    );
                }
            }
        } else if (bookingId != null && eventHistoryRepository != null && isHistoryDiffNotification(notificationType)) {
            EventHistory matchingHistory = findLatestHistoryForAction(bookingId, notificationType);
            if (matchingHistory != null) {
                previousScheduleSummary = trimToNull(matchingHistory.getPreviousValue());
                updatedScheduleSummary = trimToNull(matchingHistory.getNewValue());
                if (trimToNull(matchingHistory.getReason()) != null) {
                    reasonText = matchingHistory.getReason().trim();
                }
            }
        }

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
                actionUrl,
                null,
                null,
                null,
                null,
                reasonText,
                previousScheduleSummary,
                updatedScheduleSummary
        );
    }

    private EventChangeRequest findLatestPendingChangeRequest(Long bookingId, String notificationType) {
        if (changeRequestRepository == null || bookingId == null) {
            return null;
        }
        try {
            List<EventChangeRequest> pending = changeRequestRepository.findByBookingIdAndStatus(bookingId, ChangeRequestStatus.PENDING);
            if (pending == null || pending.isEmpty()) {
                return null;
            }
            for (EventChangeRequest cr : pending) {
                if (cr.getRequestType() != null && notificationType != null
                        && notificationType.startsWith(cr.getRequestType().name())) {
                    return cr;
                }
            }
            return pending.get(0);
        } catch (Exception ex) {
            log.debug("Could not load pending change request details for booking {}: {}", bookingId, ex.getMessage());
            return null;
        }
    }

    private EventHistory findLatestHistoryForAction(Long bookingId, String notificationType) {
        if (eventHistoryRepository == null || bookingId == null || notificationType == null) {
            return null;
        }
        try {
            List<EventHistory> history = eventHistoryRepository.findByBookingIdOrderByCreatedAtDescIdDesc(bookingId);
            for (EventHistory item : history) {
                if (notificationType.equals(item.getActionType())) {
                    return item;
                }
            }
            return null;
        } catch (Exception ex) {
            log.debug("Could not load event history details for booking {}: {}", bookingId, ex.getMessage());
            return null;
        }
    }

    private boolean isChangeRequestNotification(String notificationType) {
        return notificationType != null && (
                notificationType.equals("POSTPONEMENT_REQUESTED")
                        || notificationType.equals("VENUE_CHANGE_REQUESTED")
                        || notificationType.equals("TIME_CHANGE_REQUESTED")
                        || notificationType.equals("ATTENDANCE_CHANGE_REQUESTED")
                        || notificationType.equals("CANCELLATION_REQUESTED")
        );
    }

    private boolean isHistoryDiffNotification(String notificationType) {
        return notificationType != null && (
                notificationType.equals("ADMIN_DIRECT_EDIT")
                        || notificationType.equals("DETAILS_EDITED")
                        || notificationType.equals("EVENT_RESCHEDULED")
                        || notificationType.equals("VENUE_CHANGED")
                        || notificationType.equals("CHANGE_APPROVED")
        );
    }

    private String extractReasonText(Booking booking, String notificationType, String message) {
        if ("BOOKING_REJECTED".equals(notificationType) && booking != null
                && trimToNull(booking.getRejectionReason()) != null) {
            return booking.getRejectionReason().trim();
        }
        if (message != null) {
            int idx = message.lastIndexOf("Reason:");
            if (idx >= 0) {
                String extracted = trimToNull(message.substring(idx + "Reason:".length()));
                if (extracted != null) {
                    return extracted;
                }
            }
        }
        return null;
    }

    private String formatBookingSchedule(Venue venue,
                                         LocalDate date,
                                         LocalTime startTime,
                                         LocalTime endTime,
                                         Integer attendees,
                                         boolean wholeDay) {
        StringBuilder sb = new StringBuilder();
        if (venue != null && trimToNull(venue.getName()) != null) {
            sb.append(venue.getName().trim());
        }
        if (date != null) {
            if (!sb.isEmpty()) sb.append(" • ");
            sb.append(date.format(DISPLAY_DATE_FMT));
        }
        String slot = formatSlot(wholeDay, startTime, endTime);
        if (slot != null) {
            if (!sb.isEmpty()) sb.append(" • ");
            sb.append(slot);
        }
        if (attendees != null) {
            if (!sb.isEmpty()) sb.append(" • ");
            sb.append(attendees).append(" attendees");
        }
        return sb.isEmpty() ? null : sb.toString();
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
        return formatSlot(Boolean.TRUE.equals(booking.getWholeDay()), booking.getStartTime(), booking.getEndTime());
    }

    private String formatSlot(boolean wholeDay, LocalTime startTime, LocalTime endTime) {
        if (wholeDay) {
            return "Whole Day";
        }
        if (startTime != null && endTime != null) {
            return startTime.format(DISPLAY_TIME_FMT) + " – " + endTime.format(DISPLAY_TIME_FMT);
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

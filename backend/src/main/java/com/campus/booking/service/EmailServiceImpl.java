package com.campus.booking.service;

import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.entity.Booking;
import com.campus.booking.entity.BookingStatus;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class EmailServiceImpl implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailServiceImpl.class);
    private static final String SYSTEM_NAME = "KSIT Campus Venue Booking System";
    private static final DateTimeFormatter DATE_LONG_FMT = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME_12H_FMT = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
    private static final ClassPathResource LOGO_RESOURCE = new ClassPathResource("email/ksit-logo.png");
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{([a-zA-Z0-9_]+)\\}\\}");

    private final Map<String, String> templateCache = new ConcurrentHashMap<>();

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${spring.mail.username:noreply@campus.edu}")
    private String fromEmail;

    @Value("${app.receptionist.email:receptionist@campus.edu}")
    private String receptionistEmail;

    @Value("${app.mail.enabled:true}")
    private boolean mailEnabled;

    @Value("${app.frontend.url:http://localhost:5173}")
    private String frontendUrl;

    @Override
    public boolean isSmtpConfigured() {
        return mailEnabled && mailSender != null && mailHost != null && !mailHost.isBlank();
    }

    @Override
    public void sendNewBookingNotificationToReceptionist(Booking booking) {
        if (booking == null || receptionistEmail == null || receptionistEmail.isBlank()
                || "receptionist@campus.edu".equalsIgnoreCase(receptionistEmail.trim())) {
            return;
        }
        String base = normalizeBaseUrl(frontendUrl);
        NotificationEmailPayload payload = new NotificationEmailPayload(
                receptionistEmail,
                "Campus Facility Receptionist",
                true,
                "BOOKING_SUBMITTED",
                "New Venue Booking Request: " + safeText(booking.getTitle(), booking.getBookingReference()),
                (booking.getUser() != null ? booking.getUser().getFullName() : "A faculty member")
                        + " submitted a booking request awaiting administrator/receptionist review.",
                booking.getId(),
                booking.getBookingReference(),
                booking.getTitle(),
                booking.getStatus() != null ? booking.getStatus().name() : "PENDING",
                booking.getEffectiveVenueName(),
                booking.getEffectiveVenueType() != null
                        ? booking.getEffectiveVenueType().name().replace("_", " ")
                        : null,
                booking.getEventDate() != null ? booking.getEventDate().format(DATE_LONG_FMT) : null,
                formatDisplaySlot(booking),
                booking.getEffectiveDepartmentName(),
                booking.getUser() != null ? booking.getUser().getFullName() : null,
                booking.getUser() != null ? booking.getUser().getEmail() : null,
                booking.getAttendees(),
                booking.getPurpose(),
                base + "/admin/requests",
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        sendPortalNotificationEmail(payload);
    }

    @Override
    public void sendBookingDecisionToFaculty(Booking booking, String decision, String remarks) {
        if (booking == null || booking.getUser() == null || booking.getUser().getEmail() == null) {
            return;
        }
        boolean approved = decision != null && "APPROVED".equalsIgnoreCase(decision.trim());
        String notifType = approved ? "BOOKING_APPROVED" : "BOOKING_REJECTED";
        String base = normalizeBaseUrl(frontendUrl);
        String actionUrl = booking.getId() != null ? (base + "/bookings?bookingId=" + booking.getId()) : (base + "/bookings");
        String reason = trimToNull(remarks) != null ? remarks.trim() : trimToNull(booking.getRejectionReason());

        NotificationEmailPayload payload = new NotificationEmailPayload(
                booking.getUser().getEmail(),
                booking.getUser().getFullName(),
                false,
                notifType,
                approved ? ("Booking Approved: " + safeText(booking.getTitle(), booking.getBookingReference()))
                        : ("Booking Rejected: " + safeText(booking.getTitle(), booking.getBookingReference())),
                approved
                        ? "Your campus venue booking request has been approved for the " + SYSTEM_NAME + "."
                        : "Your campus venue booking request was declined by the campus administration.",
                booking.getId(),
                booking.getBookingReference(),
                booking.getTitle(),
                booking.getStatus() != null ? booking.getStatus().name() : (approved ? BookingStatus.APPROVED.name() : BookingStatus.REJECTED.name()),
                booking.getEffectiveVenueName(),
                booking.getEffectiveVenueType() != null
                        ? booking.getEffectiveVenueType().name().replace("_", " ")
                        : null,
                booking.getEventDate() != null ? booking.getEventDate().format(DATE_LONG_FMT) : null,
                formatDisplaySlot(booking),
                booking.getEffectiveDepartmentName(),
                booking.getUser().getFullName(),
                booking.getUser().getEmail(),
                booking.getAttendees(),
                booking.getPurpose(),
                actionUrl,
                null,
                null,
                null,
                null,
                approved ? null : reason,
                null,
                null
        );
        sendPortalNotificationEmail(payload);
    }

    @Override
    public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) {
        String recipientName = trimToNull(fullName) != null ? fullName.trim() : "Faculty Member";
        String subject = SYSTEM_NAME + " — Email Verification Code";
        String plain = renderOtpVerificationPlainText(recipientName, code, false);
        String html = renderOtpVerificationHtml(recipientName, code, false);
        return dispatchHtmlEmail(toEmail, subject, plain, html);
    }

    @Override
    public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) {
        String recipientName = trimToNull(fullName) != null ? fullName.trim() : "User";
        String subject = SYSTEM_NAME + " — Password Update Verification Code";
        String plain = renderOtpVerificationPlainText(recipientName, code, true);
        String html = renderOtpVerificationHtml(recipientName, code, true);
        return dispatchHtmlEmail(toEmail, subject, plain, html);
    }

    @Override
    public boolean sendAdminTransferVerificationCode(String toEmail, String fullName, String code) {
        String recipientName = trimToNull(fullName) != null ? fullName.trim() : "Campus Administrator";
        String subject = SYSTEM_NAME + " — Administrator Role Transfer Verification Code";
        String plain = """
                Dear %s,

                Your 6-digit verification code to confirm transferring the System Administrator role on the %s is:

                Verification Code: %s

                This code is valid for 2 minutes and can only be used once. If you did not authorize an administrator role transfer, do NOT share this code and update your account password immediately.

                Regards,
                %s
                K. S. Institute of Technology
                """.formatted(recipientName, SYSTEM_NAME, code, SYSTEM_NAME);
        String body = applyTemplate("templates/email/otp-verification.html", Map.of(
                "verificationSubtitle", escapeHtml("Administrator Role Transfer Verification"),
                "recipientName", escapeHtml(recipientName),
                "instructionText", "Use the 6-digit verification code below to authorize transferring your <strong>System Administrator</strong> role on the <strong>" + SYSTEM_NAME + "</strong>.",
                "verificationCode", escapeHtml(safeText(code, "")),
                "securityNote", escapeHtml("If you did not initiate an administrator role transfer, ignore this message and review your account credentials immediately.")
        ));
        String html = wrapWithBaseLayout(subject, "Administrator Role Transfer Verification", body);
        return dispatchHtmlEmail(toEmail, subject, plain, html);
    }

    public String renderOtpVerificationPlainText(String recipientName, String code, boolean passwordChange) {
        String purposeLine = passwordChange
                ? "Your 6-digit verification code to update your account password on the " + SYSTEM_NAME + " is:"
                : "Your 6-digit verification code to verify your email address on the " + SYSTEM_NAME + " is:";
        String securityLine = passwordChange
                ? "This code is valid for 2 minutes and can only be used once. If you did not request a password update, please ignore this email and secure your account."
                : "This code is valid for 2 minutes and can only be used once. If you did not initiate this registration, please ignore this email.";
        return """
                Dear %s,

                %s

                Verification Code: %s

                %s

                Regards,
                %s
                K. S. Institute of Technology
                """.formatted(recipientName, purposeLine, code, securityLine, SYSTEM_NAME);
    }

    public String renderOtpVerificationHtml(String recipientName, String code, boolean passwordChange) {
        String subtitle = passwordChange ? "Password Update Verification" : "Email Address Verification";
        String headerTitle = passwordChange ? "Password Update Verification Code" : "Email Verification Code";
        String instruction = passwordChange
                ? "Use the 6-digit code below to confirm your password update request on the <strong>" + SYSTEM_NAME + "</strong>."
                : "Use the 6-digit code below to verify your institutional email address on the <strong>" + SYSTEM_NAME + "</strong>.";
        String securityNote = passwordChange
                ? "If you did not request a password change, you can safely ignore this email and review your account security settings."
                : "If you did not initiate account registration, no further action is required and you may safely ignore this email.";

        String body = applyTemplate("templates/email/otp-verification.html", Map.of(
                "verificationSubtitle", escapeHtml(subtitle),
                "recipientName", escapeHtml(recipientName),
                "instructionText", instruction,
                "verificationCode", escapeHtml(safeText(code, "")),
                "securityNote", escapeHtml(securityNote)
        ));

        return wrapWithBaseLayout(SYSTEM_NAME + " — " + headerTitle, headerTitle, body);
    }

    @Async
    @Override
    public void sendPortalNotificationEmail(NotificationEmailPayload payload) {
        if (payload == null || payload.recipientEmail() == null || payload.recipientEmail().isBlank()) {
            return;
        }

        String subject = resolveEmailSubject(payload);
        String plain = renderNotificationEmailPlainText(payload);
        String html = renderNotificationEmailHtml(payload);
        dispatchHtmlEmail(payload.recipientEmail(), subject, plain, html);
    }

    public String resolveEmailSubject(NotificationEmailPayload payload) {
        if (payload == null) {
            return SYSTEM_NAME + " — Notification";
        }
        String type = safeText(payload.notificationType(), "");
        String ref = trimToNull(payload.bookingReference());
        String eventTitle = trimToNull(payload.eventTitle());
        String subjectSuffix = ref != null ? (" (" + ref + ")") : (eventTitle != null ? (" — " + eventTitle) : "");

        return switch (type) {
            case "FACULTY_REGISTRATION_PENDING" ->
                    "New Faculty Registration — Approval Required | " + SYSTEM_NAME;
            case "FACULTY_REGISTRATION_APPROVED" ->
                    "Faculty Account Approved — Welcome to " + SYSTEM_NAME;
            case "FACULTY_REGISTRATION_REJECTED" ->
                    "Faculty Registration Declined — " + SYSTEM_NAME;
            case "ADMIN_ROLE_TRANSFERRED_IN" ->
                    "Administrator Role Assigned — " + SYSTEM_NAME;
            case "ADMIN_ROLE_TRANSFERRED_OUT" ->
                    "Administrator Role Transfer Confirmed — " + SYSTEM_NAME;
            case "BOOKING_SUBMITTED" ->
                    "Administrator Action Required: New Booking Request" + subjectSuffix + " | " + SYSTEM_NAME;
            case "POSTPONEMENT_REQUESTED", "VENUE_CHANGE_REQUESTED", "TIME_CHANGE_REQUESTED", "ATTENDANCE_CHANGE_REQUESTED" ->
                    "Awaiting Review: " + safeText(payload.title(), "Booking Change Request") + (ref != null ? " (" + ref + ")" : "") + " | " + SYSTEM_NAME;
            case "CANCELLATION_REQUESTED" ->
                    "Awaiting Review: Cancellation Request" + subjectSuffix + " | " + SYSTEM_NAME;
            case "BOOKING_APPROVED" ->
                    "Booking Approved" + subjectSuffix + " — " + SYSTEM_NAME;
            case "EVENT_RESCHEDULED", "VENUE_CHANGED", "CHANGE_APPROVED" ->
                    safeText(payload.title(), "Change Request Approved") + (ref != null ? " (" + ref + ")" : "") + " — " + SYSTEM_NAME;
            case "BOOKING_REJECTED" ->
                    "Booking Request Declined" + subjectSuffix + " — " + SYSTEM_NAME;
            case "CHANGE_REJECTED", "CANCELLATION_REJECTED" ->
                    safeText(payload.title(), "Request Declined") + (ref != null ? " (" + ref + ")" : "") + " — " + SYSTEM_NAME;
            case "ADMIN_DIRECT_EDIT" ->
                    "Administrator Event Update" + subjectSuffix + " — " + SYSTEM_NAME;
            case "DETAILS_EDITED" ->
                    "Event Details Updated by Organiser" + subjectSuffix + " — " + SYSTEM_NAME;
            case "EVENT_CANCELLED", "BOOKING_CANCELLED_BY_FACULTY" ->
                    safeText(payload.title(), "Event Cancelled") + (ref != null ? " (" + ref + ")" : "") + " — " + SYSTEM_NAME;
            default ->
                    safeText(payload.title(), "Notification") + " — " + SYSTEM_NAME;
        };
    }

    public String renderNotificationEmailPlainText(NotificationEmailPayload payload) {
        if (payload == null) {
            return "";
        }
        if ("FACULTY_REGISTRATION_PENDING".equals(payload.notificationType())) {
            return buildAdminFacultyRegistrationPlainText(payload);
        }

        EmailVisualMeta meta = resolveVisualMeta(payload);
        String recipientName = trimToNull(payload.recipientName()) != null
                ? payload.recipientName().trim()
                : (payload.recipientIsAdmin() ? "Campus Administrator" : "Faculty Member");

        StringBuilder plain = new StringBuilder();
        plain.append("[").append(SYSTEM_NAME).append(" — ").append(meta.badgeTitle()).append("]\n\n");
        plain.append("Dear ").append(recipientName).append(",\n\n");
        plain.append(cleanLeadMessage(payload, meta)).append("\n\n");

        if (trimToNull(meta.reasonValue()) != null) {
            plain.append(meta.reasonHeading()).append(":\n")
                 .append(meta.reasonValue()).append("\n\n");
        }

        if (trimToNull(payload.previousScheduleSummary()) != null || trimToNull(payload.updatedScheduleSummary()) != null) {
            plain.append("Schedule & Modification Comparison:\n");
            if (trimToNull(payload.previousScheduleSummary()) != null) {
                plain.append("• ").append(meta.previousBlockLabel()).append(": ")
                     .append(payload.previousScheduleSummary().trim()).append("\n");
            }
            if (trimToNull(payload.updatedScheduleSummary()) != null) {
                plain.append("• ").append(meta.updatedBlockLabel()).append(": ")
                     .append(payload.updatedScheduleSummary().trim()).append("\n");
            }
            plain.append("\n");
        }

        plain.append(meta.detailsHeading()).append(":\n");
        appendPlainDetail(plain, "Booking Reference", payload.bookingReference());
        appendPlainDetail(plain, "Event Title", payload.eventTitle());
        appendPlainDetail(plain, "Venue", formatVenueLabel(payload));
        appendPlainDetail(plain, "Event Date", payload.eventDate());
        appendPlainDetail(plain, "Event Time", payload.slotText());
        appendPlainDetail(plain, "Department", payload.departmentName());
        if (meta.isFacultyAccountDecision()) {
            boolean isAdminTransfer = "ADMIN_ROLE_TRANSFERRED_IN".equals(payload.notificationType())
                    || "ADMIN_ROLE_TRANSFERRED_OUT".equals(payload.notificationType());
            appendPlainDetail(plain, isAdminTransfer ? "Account Holder" : "Faculty Name", payload.organizerName());
            appendPlainDetail(plain, "Email Address", payload.organizerEmail());
            appendPlainDetail(plain, "Designation", payload.facultyDesignation());
            appendPlainDetail(plain, isAdminTransfer ? "Transfer Timestamp" : "Faculty ID",
                    isAdminTransfer ? payload.submittedAt() : payload.facultyStaffId());
            appendPlainDetail(plain, isAdminTransfer ? "Assigned Role & Status" : "Account Status", payload.bookingStatus());
        } else {
            appendPlainDetail(plain, "Faculty Organiser",
                    payload.organizerName() != null
                            ? payload.organizerName() + (payload.organizerEmail() != null ? " <" + payload.organizerEmail() + ">" : "")
                            : null);
            if (payload.attendees() != null) {
                appendPlainDetail(plain, "Expected Attendees", String.valueOf(payload.attendees()));
            }
            appendPlainDetail(plain, "Purpose / Agenda", payload.purpose());
            appendPlainDetail(plain, "Current Booking Status", payload.bookingStatus());
        }

        if (trimToNull(payload.actionUrl()) != null) {
            plain.append("\n").append(meta.ctaLabel()).append(":\n")
                 .append(payload.actionUrl().trim()).append("\n");
        }

        plain.append("\nRegards,\n")
             .append(SYSTEM_NAME).append("\n")
             .append("K. S. Institute of Technology\n")
             .append("This is an automated notification. Please do not reply directly to this email.");
        return plain.toString();
    }

    public String renderNotificationEmailHtml(NotificationEmailPayload payload) {
        if (payload == null) {
            return "";
        }
        if ("FACULTY_REGISTRATION_PENDING".equals(payload.notificationType())) {
            return buildAdminFacultyRegistrationHtml(payload);
        }

        EmailVisualMeta meta = resolveVisualMeta(payload);
        String recipientName = trimToNull(payload.recipientName()) != null
                ? payload.recipientName().trim()
                : (payload.recipientIsAdmin() ? "Campus Administrator" : "Faculty Member");

        String statusBannerHtml = """
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="margin:0 0 18px;">
                  <tr>
                    <td style="background-color:%s;border:1px solid %s;border-left:4px solid %s;border-radius:8px;padding:12px 14px;">
                      <div style="font-size:11px;font-weight:700;letter-spacing:0.06em;text-transform:uppercase;color:%s;">
                        %s
                      </div>
                      <div style="font-size:14px;font-weight:700;color:%s;margin-top:3px;">
                        %s
                      </div>
                    </td>
                  </tr>
                </table>
                """.formatted(
                meta.bannerBg(),
                meta.bannerBorder(),
                meta.bannerAccent(),
                meta.bannerKickerColor(),
                HtmlUtils.htmlEscape(meta.badgeKicker(), StandardCharsets.UTF_8.name()),
                meta.bannerTitleColor(),
                HtmlUtils.htmlEscape(meta.badgeTitle(), StandardCharsets.UTF_8.name())
        );

        String referenceBadgeHtml = "";
        if (trimToNull(payload.bookingReference()) != null) {
            referenceBadgeHtml = """
                    <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="margin:0 0 16px;">
                      <tr>
                        <td style="background-color:#f1f5fb;border:1px solid #d9e3f0;border-radius:8px;padding:10px 14px;">
                          <span style="font-size:11px;font-weight:700;letter-spacing:0.05em;text-transform:uppercase;color:#475569;">Booking Reference: </span>
                          <span style="font-family:'Courier New',Courier,monospace;font-size:14px;font-weight:700;color:#171973;">%s</span>
                        </td>
                      </tr>
                    </table>
                    """.formatted(HtmlUtils.htmlEscape(payload.bookingReference().trim(), StandardCharsets.UTF_8.name()));
        }

        String reasonBlockHtml = "";
        if (trimToNull(meta.reasonValue()) != null) {
            reasonBlockHtml = """
                    <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="margin:0 0 18px;">
                      <tr>
                        <td style="background-color:%s;border:1px solid %s;border-left:4px solid %s;border-radius:8px;padding:12px 14px;">
                          <div style="font-size:11px;font-weight:700;letter-spacing:0.05em;text-transform:uppercase;color:%s;margin-bottom:4px;">
                            %s
                          </div>
                          <div style="font-size:13px;line-height:1.55;color:%s;font-weight:600;">
                            %s
                          </div>
                        </td>
                      </tr>
                    </table>
                    """.formatted(
                    meta.reasonBg(),
                    meta.reasonBorder(),
                    meta.reasonAccent(),
                    meta.reasonLabelColor(),
                    HtmlUtils.htmlEscape(meta.reasonHeading(), StandardCharsets.UTF_8.name()),
                    meta.reasonTextColor(),
                    HtmlUtils.htmlEscape(meta.reasonValue().trim(), StandardCharsets.UTF_8.name())
            );
        }

        String comparisonBlockHtml = buildComparisonBlockHtml(payload, meta);

        StringBuilder rowsHtml = new StringBuilder();
        appendHtmlRow(rowsHtml, "Booking Reference", payload.bookingReference());
        appendHtmlRow(rowsHtml, "Event Title", payload.eventTitle());
        appendHtmlRow(rowsHtml, "Venue", formatVenueLabel(payload));
        appendHtmlRow(rowsHtml, "Event Date", payload.eventDate());
        appendHtmlRow(rowsHtml, "Event Time", payload.slotText());
        appendHtmlRow(rowsHtml, "Department", payload.departmentName());
        if (meta.isFacultyAccountDecision()) {
            boolean isAdminTransfer = "ADMIN_ROLE_TRANSFERRED_IN".equals(payload.notificationType())
                    || "ADMIN_ROLE_TRANSFERRED_OUT".equals(payload.notificationType());
            appendHtmlRow(rowsHtml, isAdminTransfer ? "Account Holder" : "Faculty Name", payload.organizerName());
            appendHtmlRow(rowsHtml, "Email Address", payload.organizerEmail());
            appendHtmlRow(rowsHtml, "Designation", payload.facultyDesignation());
            appendHtmlRow(rowsHtml, isAdminTransfer ? "Transfer Timestamp" : "Faculty ID",
                    isAdminTransfer ? payload.submittedAt() : payload.facultyStaffId());
            appendHtmlRow(rowsHtml, isAdminTransfer ? "Assigned Role & Status" : "Account Status", payload.bookingStatus());
        } else {
            appendHtmlRow(rowsHtml, "Faculty Organiser",
                    payload.organizerName() != null
                            ? payload.organizerName() + (payload.organizerEmail() != null ? " (" + payload.organizerEmail() + ")" : "")
                            : null);
            if (payload.attendees() != null) {
                appendHtmlRow(rowsHtml, "Expected Attendees", String.valueOf(payload.attendees()));
            }
            appendHtmlRow(rowsHtml, "Purpose / Agenda", payload.purpose());
            appendHtmlRow(rowsHtml, "Current Booking Status", payload.bookingStatus());
        }

        String detailsSectionHtml = rowsHtml.isEmpty() ? "" : """
                <div style="font-size:12px;font-weight:700;color:#171973;margin:0 0 8px;text-transform:uppercase;letter-spacing:0.05em;">
                  %s
                </div>
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="width:100%%;border-collapse:collapse;border:1px solid #d9e3f0;border-radius:8px;font-size:13px;margin-bottom:18px;">
                  %s
                </table>
                """.formatted(HtmlUtils.htmlEscape(meta.detailsHeading(), StandardCharsets.UTF_8.name()), rowsHtml);

        String ctaBlockHtml = buildCtaBlockHtml(payload.actionUrl(), meta.ctaLabel());

        String body = applyTemplate("templates/email/notification-booking.html", Map.of(
                "statusBannerHtml", statusBannerHtml,
                "recipientName", HtmlUtils.htmlEscape(recipientName, StandardCharsets.UTF_8.name()),
                "leadMessage", HtmlUtils.htmlEscape(cleanLeadMessage(payload, meta), StandardCharsets.UTF_8.name()),
                "referenceBadgeHtml", referenceBadgeHtml,
                "reasonBlockHtml", reasonBlockHtml,
                "comparisonBlockHtml", comparisonBlockHtml,
                "detailsSectionHtml", detailsSectionHtml,
                "ctaBlockHtml", ctaBlockHtml
        ));

        return wrapWithBaseLayout(resolveEmailSubject(payload), meta.headerTitle(), body);
    }

    public String buildAdminFacultyRegistrationPlainText(NotificationEmailPayload payload) {
        String recipientName = (payload.recipientName() != null && !payload.recipientName().isBlank())
                ? payload.recipientName().trim()
                : "Campus Administrator";
        String intro = (payload.message() != null && !payload.message().isBlank())
                ? payload.message().trim()
                : "A new faculty member has submitted a registration request for the " + SYSTEM_NAME + ". Please review the information below and take the appropriate action.";

        StringBuilder plain = new StringBuilder();
        plain.append("[").append(SYSTEM_NAME).append(" — Administrator Action Required]\n\n");
        plain.append("Dear ").append(recipientName).append(",\n\n");
        plain.append(intro).append("\n\n");

        plain.append("Faculty Details:\n");
        appendPlainDetail(plain, "Full Name", payload.organizerName());
        appendPlainDetail(plain, "Department", payload.departmentName());
        appendPlainDetail(plain, "Email Address", payload.organizerEmail());
        appendPlainDetail(plain, "Designation", payload.facultyDesignation());
        appendPlainDetail(plain, "Faculty ID", payload.facultyStaffId());

        plain.append("\nRegistration Information:\n");
        appendPlainDetail(plain, "Registration Method", payload.registrationMethod());
        appendPlainDetail(plain, "Submission Date and Time", payload.submittedAt());
        appendPlainDetail(plain, "Account Status",
                (payload.bookingStatus() != null && !payload.bookingStatus().isBlank())
                        ? payload.bookingStatus()
                        : "Pending Approval");

        plain.append("\nAdmin Action:\n");
        plain.append("Please review this registration through the administrator portal and approve or decline the account.\n");
        if (payload.actionUrl() != null && !payload.actionUrl().isBlank()) {
            plain.append("Review Pending Faculty Registrations:\n").append(payload.actionUrl()).append("\n");
        }
        plain.append("\nRegards,\n")
             .append(SYSTEM_NAME).append("\n")
             .append("K. S. Institute of Technology\n")
             .append("This is an automated notification. Please do not reply directly to this email.");
        return plain.toString();
    }

    public String buildAdminFacultyRegistrationHtml(NotificationEmailPayload payload) {
        String recipientName = (payload.recipientName() != null && !payload.recipientName().isBlank())
                ? payload.recipientName().trim()
                : "Campus Administrator";
        String intro = (payload.message() != null && !payload.message().isBlank())
                ? payload.message().trim()
                : "A new faculty member has submitted a registration request for the " + SYSTEM_NAME + ". Please review the information below and take the appropriate action.";

        StringBuilder facultyRows = new StringBuilder();
        appendHtmlRow(facultyRows, "Full Name", payload.organizerName());
        appendHtmlRow(facultyRows, "Department", payload.departmentName());
        appendHtmlRow(facultyRows, "Email Address", payload.organizerEmail());
        appendHtmlRow(facultyRows, "Designation", payload.facultyDesignation());
        appendHtmlRow(facultyRows, "Faculty ID", payload.facultyStaffId());

        StringBuilder registrationRows = new StringBuilder();
        appendHtmlRow(registrationRows, "Registration Method", payload.registrationMethod());
        appendHtmlRow(registrationRows, "Submission Date and Time", payload.submittedAt());
        appendHtmlRow(registrationRows, "Account Status",
                (payload.bookingStatus() != null && !payload.bookingStatus().isBlank())
                        ? payload.bookingStatus()
                        : "Pending Approval");

        String ctaBlockHtml = buildCtaBlockHtml(payload.actionUrl(), "Review Pending Faculty Registrations");

        String body = applyTemplate("templates/email/notification-faculty-registration.html", Map.of(
                "recipientName", HtmlUtils.htmlEscape(recipientName, StandardCharsets.UTF_8.name()),
                "introMessage", HtmlUtils.htmlEscape(intro, StandardCharsets.UTF_8.name()),
                "facultyRowsHtml", facultyRows.toString(),
                "registrationRowsHtml", registrationRows.toString(),
                "ctaBlockHtml", ctaBlockHtml
        ));

        return wrapWithBaseLayout(
                "New Faculty Registration — Approval Required | " + SYSTEM_NAME,
                "New Faculty Registration — Approval Required",
                body
        );
    }

    private String wrapWithBaseLayout(String documentTitle, String headerTitle, String bodyContent) {
        return applyTemplate("templates/email/base-layout.html", Map.of(
                "documentTitle", HtmlUtils.htmlEscape(safeText(documentTitle, SYSTEM_NAME), StandardCharsets.UTF_8.name()),
                "logoCellHtml", buildLogoCellHtml(),
                "headerTitle", HtmlUtils.htmlEscape(safeText(headerTitle, SYSTEM_NAME), StandardCharsets.UTF_8.name()),
                "bodyContent", bodyContent
        ));
    }

    private String buildLogoCellHtml() {
        if (!LOGO_RESOURCE.exists()) {
            return "";
        }
        return """
                <td class="logo-cell" width="66" valign="middle" style="width:66px;padding-right:14px;">
                  <table role="presentation" cellpadding="0" cellspacing="0" border="0" style="background-color:#ffffff;border:1px solid #d9e3f0;border-radius:8px;padding:4px;">
                    <tr>
                      <td align="center" valign="middle">
                        <img src="cid:ksitLogo" width="48" height="48" alt="K. S. Institute of Technology Official Logo" style="display:block;width:48px;height:auto;border:0;outline:none;text-decoration:none;border-radius:4px;" />
                      </td>
                    </tr>
                  </table>
                </td>
                """;
    }

    private String buildComparisonBlockHtml(NotificationEmailPayload payload, EmailVisualMeta meta) {
        String prev = trimToNull(payload.previousScheduleSummary());
        String next = trimToNull(payload.updatedScheduleSummary());
        if (prev == null && next == null) {
            return "";
        }

        StringBuilder html = new StringBuilder();
        html.append("""
                <div style="font-size:12px;font-weight:700;color:#171973;margin:0 0 8px;text-transform:uppercase;letter-spacing:0.05em;">
                  Schedule Comparison
                </div>
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="margin:0 0 18px;">
                """);

        if (prev != null) {
            html.append("""
                      <tr>
                        <td style="background-color:#f8fafc;border:1px solid #cbd5e1;border-left:4px solid #64748b;border-radius:8px;padding:11px 14px;">
                          <div style="font-size:11px;font-weight:700;letter-spacing:0.05em;text-transform:uppercase;color:#475569;margin-bottom:4px;">
                            %s
                          </div>
                          <div style="font-size:13px;line-height:1.5;color:#1e293b;">
                            %s
                          </div>
                        </td>
                      </tr>
                    """.formatted(escapeHtml(meta.previousBlockLabel()), escapeHtml(prev)));
            if (next != null) {
                html.append("<tr><td style=\"height:8px;font-size:1px;line-height:1px;\">&nbsp;</td></tr>");
            }
        }

        if (next != null) {
            html.append("""
                      <tr>
                        <td style="background-color:%s;border:1px solid %s;border-left:4px solid %s;border-radius:8px;padding:11px 14px;">
                          <div style="font-size:11px;font-weight:700;letter-spacing:0.05em;text-transform:uppercase;color:%s;margin-bottom:4px;">
                            %s
                          </div>
                          <div style="font-size:13px;line-height:1.5;color:%s;font-weight:700;">
                            %s
                          </div>
                        </td>
                      </tr>
                    """.formatted(
                    meta.updatedBg(),
                    meta.updatedBorder(),
                    meta.updatedAccent(),
                    meta.updatedLabelColor(),
                    escapeHtml(meta.updatedBlockLabel()),
                    meta.updatedTextColor(),
                    escapeHtml(next)
            ));
        }

        html.append("</table>");
        return html.toString();
    }

    private String buildCtaBlockHtml(String actionUrl, String ctaLabel) {
        String safeActionUrl = trimToNull(actionUrl) != null ? escapeHtml(actionUrl.trim()) : "";
        if (safeActionUrl.isBlank()) {
            return "";
        }
        String label = escapeHtml(safeText(ctaLabel, "Open " + SYSTEM_NAME));
        return """
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="margin:20px 0 6px;">
                  <tr>
                    <td>
                      <a href="%s" class="cta-button" style="display:inline-block;background-color:#171973;color:#ffffff;text-decoration:none;font-weight:700;padding:12px 22px;border-radius:8px;font-size:14px;border-bottom:3px solid #f5a04d;">
                        %s &rarr;
                      </a>
                    </td>
                  </tr>
                  <tr>
                    <td style="padding-top:10px;font-size:12px;color:#64748b;word-break:break-all;">
                      Direct link: <a href="%s" style="color:#171973;text-decoration:underline;">%s</a>
                    </td>
                  </tr>
                </table>
                """.formatted(safeActionUrl, label, safeActionUrl, safeActionUrl);
    }

    private EmailVisualMeta resolveVisualMeta(NotificationEmailPayload payload) {
        String type = safeText(payload.notificationType(), "");
        String reason = trimToNull(payload.reasonText());

        return switch (type) {
            case "BOOKING_SUBMITTED" -> new EmailVisualMeta(
                    "New Venue Booking Request",
                    "Administrator Action Required",
                    "New booking request awaiting administrator review",
                    "#fffbeb", "#fde68a", "#f59e0b", "#92400e", "#78350f",
                    "Reason / Notes", reason,
                    "#f1f5fb", "#d9e3f0", "#171973", "#171973", "#172554",
                    "Original Details", "Updated Details",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Booking Request Details",
                    "Review Booking Request",
                    false
            );
            case "POSTPONEMENT_REQUESTED", "VENUE_CHANGE_REQUESTED", "TIME_CHANGE_REQUESTED", "ATTENDANCE_CHANGE_REQUESTED" -> new EmailVisualMeta(
                    safeText(payload.title(), "Booking Change Request"),
                    "Awaiting Administrator Review",
                    "Faculty member requested a schedule or venue modification",
                    "#fffbeb", "#fde68a", "#d97706", "#92400e", "#78350f",
                    "Reason Provided by Faculty", reason,
                    "#f1f5fb", "#d9e3f0", "#171973", "#171973", "#172554",
                    "Original Booking Information", "Requested Change",
                    "#fffbeb", "#fcd34d", "#d97706", "#92400e", "#78350f",
                    "Current Booking Details",
                    "Review Change Request",
                    false
            );
            case "CANCELLATION_REQUESTED" -> new EmailVisualMeta(
                    "Event Cancellation Request",
                    "Awaiting Administrator Review",
                    "Faculty member requested cancellation of an approved booking",
                    "#fffbeb", "#fde68a", "#d97706", "#92400e", "#78350f",
                    "Reason Provided by Faculty", reason,
                    "#fef2f2", "#fecaca", "#dc2626", "#991b1b", "#7f1d1d",
                    "Original Booking Information", "Requested Action",
                    "#fef2f2", "#fecaca", "#dc2626", "#991b1b", "#7f1d1d",
                    "Current Booking Details",
                    "Review Cancellation Request",
                    false
            );
            case "BOOKING_APPROVED" -> new EmailVisualMeta(
                    "Booking Request Approved",
                    "Approved & Confirmed",
                    "Your campus venue reservation is approved",
                    "#ecfdf5", "#a7f3d0", "#10b981", "#065f46", "#064e3b",
                    "Administrative Remarks", reason,
                    "#ecfdf5", "#a7f3d0", "#10b981", "#065f46", "#064e3b",
                    "Previous Details", "Confirmed Details",
                    "#ecfdf5", "#a7f3d0", "#10b981", "#065f46", "#064e3b",
                    "Confirmed Booking Details",
                    "View Confirmed Booking",
                    false
            );
            case "EVENT_RESCHEDULED", "VENUE_CHANGED", "CHANGE_APPROVED" -> new EmailVisualMeta(
                    safeText(payload.title(), "Change Request Approved"),
                    "Change Request Approved",
                    "Your booking modification has been approved and applied",
                    "#ecfdf5", "#a7f3d0", "#10b981", "#065f46", "#064e3b",
                    "Faculty Request Reason", reason,
                    "#f1f5fb", "#d9e3f0", "#171973", "#171973", "#172554",
                    "Previous Booking Details", "Approved Updated Details",
                    "#ecfdf5", "#a7f3d0", "#10b981", "#065f46", "#064e3b",
                    "Final Booking Details",
                    "View Updated Booking",
                    false
            );
            case "BOOKING_REJECTED" -> new EmailVisualMeta(
                    "Booking Request Declined",
                    "Status: Rejected",
                    "Your booking request was not approved",
                    "#fef2f2", "#fecaca", "#ef4444", "#991b1b", "#7f1d1d",
                    "Rejection Reason", reason,
                    "#fef2f2", "#fca5a5", "#dc2626", "#991b1b", "#7f1d1d",
                    "Previous Details", "Updated Details",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Booking Details",
                    "View Booking Details",
                    false
            );
            case "CHANGE_REJECTED", "CANCELLATION_REJECTED" -> new EmailVisualMeta(
                    safeText(payload.title(), "Request Declined"),
                    "Change Request Rejected",
                    "Original approved booking schedule remains active",
                    "#fef2f2", "#fecaca", "#ef4444", "#991b1b", "#7f1d1d",
                    "Administrator Rejection Reason", reason,
                    "#fef2f2", "#fca5a5", "#dc2626", "#991b1b", "#7f1d1d",
                    "Previous Details", "Updated Details",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Preserved Booking Details",
                    "View Booking Details",
                    false
            );
            case "ADMIN_DIRECT_EDIT" -> new EmailVisualMeta(
                    "Event Updated by Administrator",
                    "Administrator Modification Notice",
                    "An administrator has modified an existing booking",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Reason for Administrative Update", reason,
                    "#f1f5fb", "#d9e3f0", "#171973", "#171973", "#172554",
                    "Previous Booking Details", "Updated Booking Details",
                    "#eff6ff", "#93c5fd", "#171973", "#171973", "#10245a",
                    "Current Event Details",
                    "View Updated Event",
                    false
            );
            case "DETAILS_EDITED" -> new EmailVisualMeta(
                    "Event Details Updated",
                    "Faculty Update Notice",
                    "Faculty organiser updated event details",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Update Note", reason,
                    "#f1f5fb", "#d9e3f0", "#171973", "#171973", "#172554",
                    "Previous Details", "Updated Details",
                    "#eff6ff", "#93c5fd", "#171973", "#171973", "#10245a",
                    "Updated Event Details",
                    "View Event in Admin Portal",
                    false
            );
            case "EVENT_CANCELLED", "BOOKING_CANCELLED_BY_FACULTY" -> new EmailVisualMeta(
                    safeText(payload.title(), "Booking Cancelled"),
                    "Status: Cancelled",
                    "This venue booking has been cancelled",
                    "#fef2f2", "#fecaca", "#ef4444", "#991b1b", "#7f1d1d",
                    "Cancellation Reason", reason,
                    "#fef2f2", "#fca5a5", "#dc2626", "#991b1b", "#7f1d1d",
                    "Previous Details", "Updated Details",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Cancelled Booking Details",
                    payload.recipientIsAdmin() ? "View Bookings in Admin Portal" : "View Booking History",
                    false
            );
            case "FACULTY_REGISTRATION_APPROVED" -> new EmailVisualMeta(
                    "Faculty Account Approved — Welcome to " + SYSTEM_NAME,
                    "Account Approved & Active",
                    "Welcome to the " + SYSTEM_NAME,
                    "#ecfdf5", "#a7f3d0", "#10b981", "#065f46", "#064e3b",
                    "Administrator Note", reason,
                    "#f1f5fb", "#d9e3f0", "#171973", "#171973", "#172554",
                    "Previous Details", "Updated Details",
                    "#ecfdf5", "#a7f3d0", "#10b981", "#065f46", "#064e3b",
                    "Faculty Account Details",
                    "Sign In to " + SYSTEM_NAME,
                    true
            );
            case "FACULTY_REGISTRATION_REJECTED" -> new EmailVisualMeta(
                    "Faculty Registration Declined",
                    "Account Registration Declined",
                    "Your faculty account registration was not approved",
                    "#fef2f2", "#fecaca", "#ef4444", "#991b1b", "#7f1d1d",
                    "Administrator Reason / Remarks", reason,
                    "#fef2f2", "#fca5a5", "#dc2626", "#991b1b", "#7f1d1d",
                    "Previous Details", "Updated Details",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Submitted Account Details",
                    "Return to " + SYSTEM_NAME,
                    true
            );
            case "ADMIN_ROLE_TRANSFERRED_IN" -> new EmailVisualMeta(
                    "Administrator Role Assigned",
                    "System Administrator Access Active",
                    "You have been designated as System Administrator for " + SYSTEM_NAME,
                    "#ecfdf5", "#a7f3d0", "#10b981", "#065f46", "#064e3b",
                    "Transfer Audit Note", reason,
                    "#f1f5fb", "#d9e3f0", "#171973", "#171973", "#172554",
                    "Previous Role", "New Role",
                    "#ecfdf5", "#a7f3d0", "#10b981", "#065f46", "#064e3b",
                    "New Administrator Account Summary",
                    "Open Admin Portal",
                    true
            );
            case "ADMIN_ROLE_TRANSFERRED_OUT" -> new EmailVisualMeta(
                    "Administrator Role Transferred",
                    "Role Transition Completed",
                    "Administrator privileges were transferred and your account now holds Faculty access",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Transfer Audit Note", reason,
                    "#f1f5fb", "#d9e3f0", "#171973", "#171973", "#172554",
                    "Previous Role", "Current Role",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Administrator Handover Summary",
                    "Open Faculty Portal",
                    true
            );
            default -> new EmailVisualMeta(
                    safeText(payload.title(), SYSTEM_NAME + " Notification"),
                    SYSTEM_NAME,
                    safeText(payload.title(), "Portal Notification"),
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Details / Reason", reason,
                    "#f1f5fb", "#d9e3f0", "#171973", "#171973", "#172554",
                    "Previous Details", "Updated Details",
                    "#eff6ff", "#bfdbfe", "#171973", "#171973", "#10245a",
                    "Event & Requisition Details",
                    payload.recipientIsAdmin() ? "Open Admin Portal" : "View Booking",
                    false
            );
        };
    }

    private String cleanLeadMessage(NotificationEmailPayload payload, EmailVisualMeta meta) {
        String raw = trimToNull(payload.message());
        if (raw == null) {
            return meta.badgeTitle();
        }
        String type = safeText(payload.notificationType(), "");
        if ("FACULTY_REGISTRATION_APPROVED".equals(type)) {
            return raw.replace("KSIT Portal", SYSTEM_NAME);
        }
        if (trimToNull(meta.reasonValue()) != null) {
            int reasonIdx = raw.lastIndexOf("Reason:");
            if (reasonIdx > 0) {
                String trimmedLead = raw.substring(0, reasonIdx).trim();
                if (trimmedLead.endsWith(".")) {
                    return trimmedLead;
                }
                return trimmedLead + ".";
            }
        }
        return raw;
    }

    private String formatDisplaySlot(Booking booking) {
        if (booking == null) return null;
        if (Boolean.TRUE.equals(booking.getWholeDay())) {
            return "Whole Day";
        }
        if (booking.getStartTime() != null && booking.getEndTime() != null) {
            return booking.getStartTime().format(TIME_12H_FMT) + " – " + booking.getEndTime().format(TIME_12H_FMT);
        }
        return null;
    }

    private String formatVenueLabel(NotificationEmailPayload payload) {
        if (trimToNull(payload.venueName()) == null) {
            return null;
        }
        return trimToNull(payload.venueType()) != null
                ? payload.venueName().trim() + " (" + payload.venueType().trim() + ")"
                : payload.venueName().trim();
    }

    private void appendPlainDetail(StringBuilder sb, String label, String value) {
        if (value != null && !value.isBlank()) {
            sb.append("• ").append(label).append(": ").append(value.trim()).append("\n");
        }
    }

    private void appendHtmlRow(StringBuilder sb, String label, String value) {
        if (value != null && !value.isBlank()) {
            sb.append("<tr>")
              .append("<td class=\"detail-label\" style=\"padding:9px 12px;background-color:#f1f5fb;border-bottom:1px solid #d9e3f0;font-weight:700;color:#10245a;width:36%;vertical-align:top;\">")
              .append(escapeHtml(label))
              .append("</td>")
              .append("<td class=\"detail-value\" style=\"padding:9px 12px;border-bottom:1px solid #d9e3f0;color:#172554;vertical-align:top;\">")
              .append(escapeHtml(value.trim()))
              .append("</td>")
              .append("</tr>");
        }
    }

    private static String escapeHtml(String input) {
        return input == null ? "" : HtmlUtils.htmlEscape(input, StandardCharsets.UTF_8.name());
    }

    private String applyTemplate(String classpathLocation, Map<String, String> values) {
        String template = loadTemplate(classpathLocation);
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(template);
        StringBuilder out = new StringBuilder(template.length());
        while (matcher.find()) {
            String key = matcher.group(1);
            String replacement = values.getOrDefault(key, "");
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement != null ? replacement : ""));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private String loadTemplate(String classpathLocation) {
        return templateCache.computeIfAbsent(classpathLocation, loc -> {
            ClassPathResource res = new ClassPathResource(loc);
            try (InputStream is = res.getInputStream()) {
                return StreamUtils.copyToString(is, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                throw new IllegalStateException("Unable to load email template: " + loc, ex);
            }
        });
    }

    private boolean dispatchHtmlEmail(String to, String subject, String plainText, String htmlBody) {
        if (!isSmtpConfigured()) {
            log.info("[Email Service Notification] (SMTP simulated or not configured)\nTo: {}\nSubject: {}\nBody:\n{}",
                    to, subject, plainText);
            return false;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            String senderAddress = (fromEmail != null && !fromEmail.isBlank()) ? fromEmail : "noreply@campus.edu";
            helper.setFrom(senderAddress, SYSTEM_NAME);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(plainText, htmlBody);
            if (LOGO_RESOURCE.exists()) {
                helper.addInline("ksitLogo", LOGO_RESOURCE, "image/png");
            }
            mailSender.send(mimeMessage);
            log.info("Notification email successfully dispatched to: {}", to);
            return true;
        } catch (Exception ex) {
            log.warn("Notification email delivery failed for recipient: {}. Error: {}. Falling back to console.", to, ex.getMessage());
            log.info("[Email Service Fallback]\nTo: {}\nSubject: {}\nBody:\n{}", to, subject, plainText);
            return false;
        }
    }

    private String normalizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) return "http://localhost:5173";
        String trimmed = raw.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String safeText(String value, String fallback) {
        String clean = trimToNull(value);
        return clean != null ? clean : fallback;
    }

    private record EmailVisualMeta(
            String headerTitle,
            String badgeKicker,
            String badgeTitle,
            String bannerBg,
            String bannerBorder,
            String bannerAccent,
            String bannerKickerColor,
            String bannerTitleColor,
            String reasonHeading,
            String reasonValue,
            String reasonBg,
            String reasonBorder,
            String reasonAccent,
            String reasonLabelColor,
            String reasonTextColor,
            String previousBlockLabel,
            String updatedBlockLabel,
            String updatedBg,
            String updatedBorder,
            String updatedAccent,
            String updatedLabelColor,
            String updatedTextColor,
            String detailsHeading,
            String ctaLabel,
            boolean isFacultyAccountDecision
    ) {}
}

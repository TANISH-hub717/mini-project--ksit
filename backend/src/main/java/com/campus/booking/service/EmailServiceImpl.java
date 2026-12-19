package com.campus.booking.service;

import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.entity.Booking;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
@SuppressWarnings("null")
public class EmailServiceImpl implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailServiceImpl.class);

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

    @Override
    public void sendNewBookingNotificationToReceptionist(Booking booking) {
        if (receptionistEmail == null || receptionistEmail.isBlank()
                || "receptionist@campus.edu".equalsIgnoreCase(receptionistEmail.trim())) {
            return;
        }
        String subject = "New Venue Booking Request Needs Review: " + booking.getBookingReference();
        String body = String.format(
                """
                Dear Campus Facility Approver / Receptionist,

                A new venue booking request has been submitted and is awaiting your review:

                • Booking Reference: %s
                • Faculty Member: %s
                • College Email: %s
                • Facility / Venue: %s (%s)
                • Event Date: %s
                • Time Slot: %s - %s
                • Department / Host: %s
                • Purpose: %s
                • Expected Attendees: %d
                • Current Status: %s

                Please sign in to the Administrative Suite to review, approve, or reject this request.

                Regards,
                Campus Resource Booking & Venue Management System
                """,
                booking.getBookingReference(),
                booking.getUser() != null ? booking.getUser().getFullName() : "Faculty Member",
                booking.getUser() != null ? booking.getUser().getEmail() : "N/A",
                booking.getVenue() != null ? booking.getVenue().getName() : "Venue",
                booking.getVenue() != null ? booking.getVenue().getType() : "Hall",
                booking.getEventDate(),
                booking.getStartTime(),
                booking.getEndTime(),
                booking.getDepartmentCell() != null ? booking.getDepartmentCell().getName() : "Academic Dept",
                booking.getPurpose() != null ? booking.getPurpose() : "N/A",
                booking.getAttendees(),
                booking.getStatus()
        );

        dispatchEmail(receptionistEmail, subject, body);
    }

    @Override
    public void sendBookingDecisionToFaculty(Booking booking, String decision, String remarks) {
        if (booking.getUser() == null || booking.getUser().getEmail() == null) {
            return;
        }

        String facultyEmail = booking.getUser().getEmail();
        String subject = "Booking Request " + decision + ": " + booking.getBookingReference();
        String body = String.format(
                """
                Dear %s,

                Your campus facility booking request has been %s by the campus administration.

                • Booking Reference: %s
                • Venue: %s (%s)
                • Event Date: %s
                • Slot: %s - %s
                • Purpose: %s
                • Status: %s
                %s

                Thank you for using the College Venue Management System.

                Regards,
                Campus Facility Administration
                """,
                booking.getUser().getFullName(),
                decision.toUpperCase(),
                booking.getBookingReference(),
                booking.getVenue() != null ? booking.getVenue().getName() : "Venue",
                booking.getVenue() != null ? booking.getVenue().getType() : "Hall",
                booking.getEventDate(),
                booking.getStartTime(),
                booking.getEndTime(),
                booking.getPurpose() != null ? booking.getPurpose() : "N/A",
                booking.getStatus(),
                (remarks != null && !remarks.isBlank()) ? ("• Administrative Note / Reason: " + remarks) : ""
        );

        dispatchEmail(facultyEmail, subject, body);
    }

    @Override
    public boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code) {
        String recipientName = (fullName != null && !fullName.isBlank()) ? fullName.trim() : "Faculty Member";
        String subject = "KSIT Venue Booking — Faculty Registration Verification Code";
        String body = String.format(
                """
                Dear %s,

                Your 6-digit verification code to complete faculty registration on the KSIT Campus Venue Booking System is:

                Verification Code: %s

                This code is valid for 2 minutes. If you did not request this registration, please ignore this email.

                Regards,
                K.S. Institute of Technology — Campus Facility Administration
                """,
                recipientName,
                code
        );

        return dispatchEmail(toEmail, subject, body);
    }

    @Override
    public boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code) {
        String recipientName = (fullName != null && !fullName.isBlank()) ? fullName.trim() : "User";
        String subject = "KSIT Venue Booking — Password Update Verification Code";
        String body = String.format(
                """
                Dear %s,

                Your 6-digit verification code to update your password on the KSIT Campus Venue Booking System is:

                Verification Code: %s

                This code is valid for 2 minutes. If you did not request a password change, please ignore this email and secure your account.

                Regards,
                K.S. Institute of Technology — Campus Facility Administration
                """,
                recipientName,
                code
        );

        return dispatchEmail(toEmail, subject, body);
    }

    @Async
    @Override
    public void sendPortalNotificationEmail(NotificationEmailPayload payload) {
        if (payload == null || payload.recipientEmail() == null || payload.recipientEmail().isBlank()) {
            return;
        }

        if ("FACULTY_REGISTRATION_PENDING".equals(payload.notificationType())) {
            sendAdminFacultyRegistrationEmail(payload);
            return;
        }

        String recipientName = (payload.recipientName() != null && !payload.recipientName().isBlank())
                ? payload.recipientName().trim()
                : (payload.recipientIsAdmin() ? "Campus Administrator" : "Faculty Member");
        String subject = "[KSIT Venue Portal] " + (payload.title() != null ? payload.title() : "Portal Notification");
        boolean isAccountNotification = payload.notificationType() != null
                && payload.notificationType().startsWith("FACULTY_REGISTRATION");
        String ctaLabel = isAccountNotification
                ? (payload.recipientIsAdmin() ? "Review Faculty Directory" : "Sign In to KSIT Portal")
                : (payload.recipientIsAdmin() ? "Review in Admin Portal" : "View Booking in KSIT Portal");
        String sectionHeading = isAccountNotification ? "Faculty Account Details:" : "Event & Requisition Details:";

        StringBuilder plain = new StringBuilder();
        plain.append("Dear ").append(recipientName).append(",\n\n");
        if (payload.message() != null && !payload.message().isBlank()) {
            plain.append(payload.message()).append("\n\n");
        }
        plain.append(sectionHeading).append("\n");
        appendPlainDetail(plain, "Booking Reference", payload.bookingReference());
        appendPlainDetail(plain, "Event Title", payload.eventTitle());
        appendPlainDetail(plain, "Facility / Venue",
                payload.venueName() != null
                        ? payload.venueName() + (payload.venueType() != null ? " (" + payload.venueType() + ")" : "")
                        : null);
        appendPlainDetail(plain, "Event Date", payload.eventDate());
        appendPlainDetail(plain, "Time Slot", payload.slotText());
        appendPlainDetail(plain, "Department / Host", payload.departmentName());
        appendPlainDetail(plain, isAccountNotification ? "Faculty Member" : "Faculty Organizer",
                payload.organizerName() != null
                        ? payload.organizerName() + (payload.organizerEmail() != null ? " <" + payload.organizerEmail() + ">" : "")
                        : null);
        if (payload.attendees() != null) {
            appendPlainDetail(plain, "Expected Attendees", String.valueOf(payload.attendees()));
        }
        appendPlainDetail(plain, isAccountNotification ? "Registration Details" : "Purpose / Agenda", payload.purpose());
        appendPlainDetail(plain, "Current Status", payload.bookingStatus());
        if (payload.actionUrl() != null && !payload.actionUrl().isBlank()) {
            plain.append("\n").append(ctaLabel).append(":\n").append(payload.actionUrl()).append("\n");
        }
        plain.append("\nRegards,\nK. S. Institute of Technology — Campus Venue Booking System");

        StringBuilder rowsHtml = new StringBuilder();
        appendHtmlRow(rowsHtml, "Booking Reference", payload.bookingReference());
        appendHtmlRow(rowsHtml, "Event Title", payload.eventTitle());
        appendHtmlRow(rowsHtml, "Facility / Venue",
                payload.venueName() != null
                        ? payload.venueName() + (payload.venueType() != null ? " (" + payload.venueType() + ")" : "")
                        : null);
        appendHtmlRow(rowsHtml, "Event Date", payload.eventDate());
        appendHtmlRow(rowsHtml, "Time Slot", payload.slotText());
        appendHtmlRow(rowsHtml, "Department / Host", payload.departmentName());
        appendHtmlRow(rowsHtml, isAccountNotification ? "Faculty Member" : "Faculty Organizer",
                payload.organizerName() != null
                        ? payload.organizerName() + (payload.organizerEmail() != null ? " (" + payload.organizerEmail() + ")" : "")
                        : null);
        if (payload.attendees() != null) {
            appendHtmlRow(rowsHtml, "Expected Attendees", String.valueOf(payload.attendees()));
        }
        appendHtmlRow(rowsHtml, isAccountNotification ? "Registration Details" : "Purpose / Agenda", payload.purpose());
        appendHtmlRow(rowsHtml, "Current Status", payload.bookingStatus());

        String safeActionUrl = payload.actionUrl() != null ? HtmlUtils.htmlEscape(payload.actionUrl()) : "";
        String buttonHtml = safeActionUrl.isBlank() ? "" : String.format(
                """
                <div style="margin:24px 0 12px;">
                  <a href="%s" style="display:inline-block;background-color:#171973;color:#ffffff;text-decoration:none;font-weight:600;padding:11px 22px;border-radius:6px;font-size:14px;">%s &rarr;</a>
                </div>
                <p style="margin:6px 0 0;font-size:12px;color:#64748b;">Direct link: <a href="%s" style="color:#171973;">%s</a></p>
                """,
                safeActionUrl,
                HtmlUtils.htmlEscape(ctaLabel),
                safeActionUrl,
                safeActionUrl
        );

        String html = String.format(
                """
                <div style="font-family:Arial,Helvetica,sans-serif;background-color:#f4f6fb;padding:24px;color:#0f172a;">
                  <div style="max-width:620px;margin:0 auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:10px;overflow:hidden;">
                    <div style="background:#171973;padding:18px 24px;border-bottom:4px solid #f5a04d;">
                      <div style="color:#f5a04d;font-size:11px;font-weight:700;letter-spacing:0.08em;text-transform:uppercase;">K. S. Institute of Technology</div>
                      <div style="color:#ffffff;font-size:18px;font-weight:700;margin-top:4px;">%s</div>
                    </div>
                    <div style="padding:22px 24px;font-size:14px;line-height:1.55;">
                      <p style="margin:0 0 12px;">Dear <strong>%s</strong>,</p>
                      <p style="margin:0 0 18px;color:#334155;">%s</p>
                      %s
                      %s
                      <hr style="border:none;border-top:1px solid #e2e8f0;margin:22px 0 14px;" />
                      <p style="margin:0;font-size:12px;color:#64748b;">This automated notification mirrors your KSIT Campus Venue Booking System alert.</p>
                    </div>
                  </div>
                </div>
                """,
                HtmlUtils.htmlEscape(payload.title() != null ? payload.title() : "Campus Venue Notification"),
                HtmlUtils.htmlEscape(recipientName),
                HtmlUtils.htmlEscape(payload.message() != null ? payload.message() : ""),
                rowsHtml.isEmpty() ? "" : "<table style=\"width:100%;border-collapse:collapse;border:1px solid #e2e8f0;border-radius:6px;font-size:13px;\">" + rowsHtml + "</table>",
                buttonHtml
        );

        dispatchHtmlEmail(payload.recipientEmail(), subject, plain.toString(), html);
    }

    private void sendAdminFacultyRegistrationEmail(NotificationEmailPayload payload) {
        String subject = "New Faculty Registration — Approval Required";
        String plain = buildAdminFacultyRegistrationPlainText(payload);
        String html = buildAdminFacultyRegistrationHtml(payload);
        dispatchHtmlEmail(payload.recipientEmail(), subject, plain, html);
    }

    public String buildAdminFacultyRegistrationPlainText(NotificationEmailPayload payload) {
        String recipientName = (payload.recipientName() != null && !payload.recipientName().isBlank())
                ? payload.recipientName().trim()
                : "Campus Administrator";
        String intro = (payload.message() != null && !payload.message().isBlank())
                ? payload.message().trim()
                : "A new faculty member has submitted a registration request. Please review the information below and take the appropriate action.";

        StringBuilder plain = new StringBuilder();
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
        plain.append("\nRegards,\nK. S. Institute of Technology — Campus Venue Booking System");
        return plain.toString();
    }

    public String buildAdminFacultyRegistrationHtml(NotificationEmailPayload payload) {
        String recipientName = (payload.recipientName() != null && !payload.recipientName().isBlank())
                ? payload.recipientName().trim()
                : "Campus Administrator";
        String intro = (payload.message() != null && !payload.message().isBlank())
                ? payload.message().trim()
                : "A new faculty member has submitted a registration request. Please review the information below and take the appropriate action.";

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

        String safeActionUrl = payload.actionUrl() != null ? HtmlUtils.htmlEscape(payload.actionUrl()) : "";
        String actionBlockHtml = safeActionUrl.isBlank() ? "" : String.format(
                """
                <div style="margin:20px 0 8px;padding:16px 18px;background:#f8fafc;border:1px solid #e2e8f0;border-radius:8px;">
                  <div style="font-size:13px;font-weight:700;color:#171973;margin-bottom:6px;">Admin Action</div>
                  <p style="margin:0 0 14px;font-size:13px;color:#334155;">Please review this registration through the administrator portal and approve or decline the account.</p>
                  <a href="%s" style="display:inline-block;background-color:#171973;color:#ffffff;text-decoration:none;font-weight:600;padding:11px 22px;border-radius:6px;font-size:14px;">Review Pending Faculty Registrations &rarr;</a>
                  <p style="margin:10px 0 0;font-size:12px;color:#64748b;">Direct link: <a href="%s" style="color:#171973;">%s</a></p>
                </div>
                """,
                safeActionUrl,
                safeActionUrl,
                safeActionUrl
        );

        return String.format(
                """
                <div style="font-family:Arial,Helvetica,sans-serif;background-color:#f4f6fb;padding:24px;color:#0f172a;">
                  <div style="max-width:620px;margin:0 auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:10px;overflow:hidden;">
                    <div style="background:#171973;padding:18px 24px;border-bottom:4px solid #f5a04d;">
                      <div style="color:#f5a04d;font-size:11px;font-weight:700;letter-spacing:0.08em;text-transform:uppercase;">K. S. Institute of Technology</div>
                      <div style="color:#ffffff;font-size:18px;font-weight:700;margin-top:4px;">New Faculty Registration &mdash; Approval Required</div>
                    </div>
                    <div style="padding:22px 24px;font-size:14px;line-height:1.55;">
                      <p style="margin:0 0 12px;">Dear <strong>%s</strong>,</p>
                      <p style="margin:0 0 18px;color:#334155;">%s</p>
                      <div style="font-size:13px;font-weight:700;color:#171973;margin:0 0 8px;text-transform:uppercase;letter-spacing:0.04em;">Faculty Details</div>
                      <table style="width:100%%;border-collapse:collapse;border:1px solid #e2e8f0;border-radius:6px;font-size:13px;margin-bottom:18px;">%s</table>
                      <div style="font-size:13px;font-weight:700;color:#171973;margin:0 0 8px;text-transform:uppercase;letter-spacing:0.04em;">Registration Information</div>
                      <table style="width:100%%;border-collapse:collapse;border:1px solid #e2e8f0;border-radius:6px;font-size:13px;">%s</table>
                      %s
                      <hr style="border:none;border-top:1px solid #e2e8f0;margin:22px 0 14px;" />
                      <p style="margin:0;font-size:12px;color:#64748b;">This automated notification mirrors your KSIT Campus Venue Booking System alert.</p>
                    </div>
                  </div>
                </div>
                """,
                HtmlUtils.htmlEscape(recipientName),
                HtmlUtils.htmlEscape(intro),
                facultyRows,
                registrationRows,
                actionBlockHtml
        );
    }

    private void appendPlainDetail(StringBuilder sb, String label, String value) {
        if (value != null && !value.isBlank()) {
            sb.append("• ").append(label).append(": ").append(value).append("\n");
        }
    }

    private void appendHtmlRow(StringBuilder sb, String label, String value) {
        if (value != null && !value.isBlank()) {
            sb.append("<tr>")
              .append("<td style=\"padding:8px 12px;background:#f8fafc;border-bottom:1px solid #e2e8f0;font-weight:600;color:#475569;width:36%;\">")
              .append(HtmlUtils.htmlEscape(label))
              .append("</td>")
              .append("<td style=\"padding:8px 12px;border-bottom:1px solid #e2e8f0;color:#0f172a;\">")
              .append(HtmlUtils.htmlEscape(value))
              .append("</td>")
              .append("</tr>");
        }
    }

    private void dispatchHtmlEmail(String to, String subject, String plainText, String htmlBody) {
        if (!mailEnabled || mailSender == null || mailHost == null || mailHost.isBlank()) {
            log.info("[Email Service Notification] (SMTP simulated or not configured)\nTo: {}\nSubject: {}\nBody:\n{}",
                    to, subject, plainText);
            return;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            String senderAddress = (fromEmail != null && !fromEmail.isBlank()) ? fromEmail : "noreply@campus.edu";
            helper.setFrom(senderAddress, "KSIT Venue Booking Portal");
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(plainText, htmlBody);
            mailSender.send(mimeMessage);
            log.info("Notification email successfully dispatched to: {}", to);
        } catch (Exception ex) {
            log.warn("Notification email delivery failed for recipient: {}. Error: {}. Falling back to console.", to, ex.getMessage());
            log.info("[Email Service Fallback]\nTo: {}\nSubject: {}\nBody:\n{}", to, subject, plainText);
        }
    }

    private boolean dispatchEmail(String to, String subject, String body) {
        if (!mailEnabled || mailSender == null || mailHost == null || mailHost.isBlank()) {
            log.info("[Email Service Notification] (SMTP simulated or not configured)\nTo: {}\nSubject: {}\nBody:\n{}",
                    to, subject, body);
            return false;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            String senderAddress = (fromEmail != null && !fromEmail.isBlank()) ? fromEmail : "noreply@campus.edu";
            message.setFrom(senderAddress);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            log.info("Email notification successfully dispatched to: {}", to);
            return true;
        } catch (Exception ex) {
            log.warn("Email delivery failed for recipient: {}. Error: {}. Falling back to console.", to, ex.getMessage());
            log.info("[Email Service Fallback]\nTo: {}\nSubject: {}\nBody:\n{}", to, subject, body);
            return false;
        }
    }
}

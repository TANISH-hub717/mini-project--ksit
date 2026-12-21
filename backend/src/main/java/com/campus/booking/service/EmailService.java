package com.campus.booking.service;

import com.campus.booking.dto.NotificationEmailPayload;
import com.campus.booking.entity.Booking;

public interface EmailService {

    void sendNewBookingNotificationToReceptionist(Booking booking);

    void sendBookingDecisionToFaculty(Booking booking, String decision, String remarks);

    boolean sendRegistrationVerificationCode(String toEmail, String fullName, String code);

    boolean sendPasswordChangeVerificationCode(String toEmail, String fullName, String code);

    default boolean sendAdminTransferVerificationCode(String toEmail, String fullName, String code) {
        return sendPasswordChangeVerificationCode(toEmail, fullName, code);
    }

    void sendPortalNotificationEmail(NotificationEmailPayload payload);

    default boolean isSmtpConfigured() {
        return false;
    }
}

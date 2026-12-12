package com.campus.booking.service;

import com.campus.booking.dto.NotificationResponse;
import com.campus.booking.entity.Booking;
import com.campus.booking.entity.Notification;
import com.campus.booking.entity.User;
import com.campus.booking.exception.ResourceNotFoundException;
import com.campus.booking.repository.NotificationRepository;
import com.campus.booking.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@SuppressWarnings("null")
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(NotificationRepository notificationRepository, UserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void notifyUser(User recipient, Booking booking, String title, String message, String notificationType) {
        if (recipient == null) return;
        Notification n = new Notification(recipient, booking, title, message, notificationType);
        notificationRepository.save(n);
    }

    @Transactional
    public void notifyAdmins(Booking booking, String title, String message, String notificationType) {
        List<User> admins = userRepository.findByRoleAndIsActiveTrue("ROLE_ADMIN");
        for (User admin : admins) {
            notificationRepository.save(new Notification(admin, booking, title, message, notificationType));
        }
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
}

package com.campus.booking.controller;

import com.campus.booking.dto.ApiResponse;
import com.campus.booking.dto.NotificationResponse;
import com.campus.booking.security.UserPrincipal;
import com.campus.booking.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMyNotifications(
            @AuthenticationPrincipal UserPrincipal principal) {

        List<NotificationResponse> items = notificationService.getMyNotifications(principal.getUser());
        long unreadCount = notificationService.getUnreadCount(principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "notifications", items,
                "unreadCount", unreadCount
        )));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount(
            @AuthenticationPrincipal UserPrincipal principal) {

        long unreadCount = notificationService.getUnreadCount(principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok(Map.of("unreadCount", unreadCount)));
    }

    @PutMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsRead(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {

        NotificationResponse updated = notificationService.markAsRead(id, principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok("Notification marked as read", updated));
    }

    @PutMapping("/read-all")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllAsRead(
            @AuthenticationPrincipal UserPrincipal principal) {

        int updated = notificationService.markAllAsRead(principal.getUser());
        return ResponseEntity.ok(ApiResponse.ok("All notifications marked as read", Map.of("updatedCount", updated)));
    }
}

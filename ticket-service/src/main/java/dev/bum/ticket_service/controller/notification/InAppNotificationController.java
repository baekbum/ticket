package dev.bum.ticket_service.controller.notification;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.ticket_service.dto.notification.InAppNotificationResponse;
import dev.bum.ticket_service.dto.notification.UnreadNotificationResponse;
import dev.bum.ticket_service.service.notification.MyNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class InAppNotificationController {

    private final MyNotificationService notifications;

    @GetMapping
    public ResponseEntity<CustomPageResponse<InAppNotificationResponse>> list(
            @AuthenticationPrincipal String userId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(notifications.list(userId, page, size));
    }

    @GetMapping("/unread")
    public ResponseEntity<UnreadNotificationResponse> unreadStatus(@AuthenticationPrincipal String userId) {
        return ResponseEntity.ok(notifications.unreadStatus(userId));
    }

    @PutMapping("/{notificationId}/read")
    public ResponseEntity<Void> markRead(
            @AuthenticationPrincipal String userId,
            @PathVariable("notificationId") long notificationId
    ) {
        notifications.markRead(userId, notificationId);
        return ResponseEntity.noContent().build();
    }
}

package dev.bum.ticket_service.dto.notification;

import dev.bum.common.service.ticket.notification.InAppNotificationType;
import lombok.Builder;

import java.time.Instant;

@Builder
public record InAppNotificationResponse(
        Long notificationId,
        InAppNotificationType type,
        Long explanationId,
        Integer requestRound,
        String title,
        String messagePreview,
        Instant requestedAt,
        Instant readAt
) {
}

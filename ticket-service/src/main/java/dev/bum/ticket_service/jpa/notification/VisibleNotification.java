package dev.bum.ticket_service.jpa.notification;

import com.querydsl.core.annotations.QueryProjection;
import dev.bum.common.service.ticket.notification.InAppNotificationType;

import java.time.Instant;

public record VisibleNotification(
        Long notificationId,
        InAppNotificationType type,
        Long explanationId,
        Integer requestRound,
        String title,
        String messagePreview,
        Instant requestedAt,
        Instant readAt
) {

    @QueryProjection
    public VisibleNotification {
    }
}

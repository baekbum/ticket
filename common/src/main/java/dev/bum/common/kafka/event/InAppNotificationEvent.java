package dev.bum.common.kafka.event;

import dev.bum.common.service.ticket.notification.InAppNotificationType;
import lombok.Builder;

import java.time.Instant;

@Builder
public record InAppNotificationEvent(
        InAppNotificationType type,
        String recipientUserId,
        long sourceId,
        Integer requestRound,
        String noticeTitle,
        Instant requestedAt
) {
}

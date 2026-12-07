package dev.bum.ticket_service.dto.notification;

import lombok.Builder;

@Builder
public record UnreadNotificationResponse(boolean hasUnread) {
}

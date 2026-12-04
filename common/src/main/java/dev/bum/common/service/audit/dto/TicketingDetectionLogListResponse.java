package dev.bum.common.service.audit.dto;

import dev.bum.common.kafka.ticketing.TicketingDetectionType;

import lombok.Builder;

import java.time.Instant;

@Builder
public record TicketingDetectionLogListResponse(
        Long id,
        Long eventId,
        String userId,
        TicketingDetectionType detectionType,
        Instant occurredAt
) {
}

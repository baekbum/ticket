package dev.bum.common.notification.outbox;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "notification_outbox", indexes =
        @Index(name = "idx_notification_outbox_ready", columnList = "producer, next_attempt_at, outbox_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationOutbox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long outboxId;

    @Column(nullable = false, length = 50, updatable = false)
    private String producer;

    @Column(nullable = false, columnDefinition = "text", updatable = false)
    private String payload;

    @Column(nullable = false)
    private Instant nextAttemptAt;

    @Builder
    private NotificationOutbox(String producer, String payload, Instant nextAttemptAt) {
        this.producer = producer;
        this.payload = payload;
        this.nextAttemptAt = nextAttemptAt;
    }

    void retryAt(Instant nextAttemptAt) {
        this.nextAttemptAt = nextAttemptAt;
    }
}

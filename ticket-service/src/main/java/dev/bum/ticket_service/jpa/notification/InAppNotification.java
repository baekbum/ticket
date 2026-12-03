package dev.bum.ticket_service.jpa.notification;

import dev.bum.common.service.ticket.notification.InAppNotificationType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Check;

import java.time.Instant;

@Entity
@Table(
        name = "in_app_notifications",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_in_app_notification_request",
                columnNames = {"recipient_user_id", "explanation_id", "request_round"}
        ),
        indexes = {
                @Index(name = "uk_in_app_notification_source",
                        columnList = "source_key", unique = true),
                @Index(name = "idx_in_app_notification_recipient_latest",
                        columnList = "recipient_user_id, requested_at DESC, notification_id DESC"),
                @Index(name = "idx_in_app_notification_recipient_read", columnList = "recipient_user_id, read_at")
        }
)
@Check(name = "chk_in_app_notification_recipient", constraints = "(type = 'NOTICE') = (recipient_user_id IS NULL)")
@Check(name = "chk_in_app_notification_explanation", constraints = """
        (type IN ('EXPLANATION_REQUESTED', 'REEXPLANATION_REQUESTED')
            AND explanation_id IS NOT NULL AND request_round IS NOT NULL AND request_round > 0)
        OR (type NOT IN ('EXPLANATION_REQUESTED', 'REEXPLANATION_REQUESTED')
            AND explanation_id IS NULL AND request_round IS NULL)
        """)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InAppNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    private Long notificationId;

    @Column(name = "recipient_user_id", length = 50, updatable = false)
    private String recipientUserId;

    @Column(name = "explanation_id", updatable = false)
    private Long explanationId;

    @Column(name = "request_round", updatable = false)
    private Integer requestRound;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30, updatable = false)
    private InAppNotificationType type;

    @Column(name = "title", nullable = false, length = 100, updatable = false)
    private String title;

    @Column(name = "message_preview", length = 255, updatable = false)
    private String messagePreview;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "source_key", length = 200, updatable = false)
    private String sourceKey;

    @Builder
    private InAppNotification(
            String recipientUserId,
            Long explanationId,
            Integer requestRound,
            InAppNotificationType type,
            String title,
            String messagePreview,
            Instant requestedAt,
            String sourceKey
    ) {
        this.recipientUserId = recipientUserId;
        this.explanationId = explanationId;
        this.requestRound = requestRound;
        this.type = type;
        this.title = title;
        this.messagePreview = messagePreview;
        this.requestedAt = requestedAt;
        this.sourceKey = sourceKey;
    }

    public void markRead(Instant readAt) {
        if (this.readAt == null) {
            this.readAt = readAt;
        }
    }
}

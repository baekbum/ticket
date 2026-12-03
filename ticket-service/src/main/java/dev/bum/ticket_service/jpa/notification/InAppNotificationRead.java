package dev.bum.ticket_service.jpa.notification;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "in_app_notification_reads", uniqueConstraints = @UniqueConstraint(
        name = "uk_in_app_notification_read_user", columnNames = {"notification_id", "user_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InAppNotificationRead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_read_id")
    private Long notificationReadId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_in_app_notification_read_notification"))
    private InAppNotification notification;

    @Column(name = "user_id", nullable = false, length = 50, updatable = false)
    private String userId;

    @Column(name = "read_at", nullable = false, updatable = false)
    private Instant readAt;

    @Builder
    private InAppNotificationRead(InAppNotification notification, String userId, Instant readAt) {
        this.notification = notification;
        this.userId = userId;
        this.readAt = readAt;
    }
}

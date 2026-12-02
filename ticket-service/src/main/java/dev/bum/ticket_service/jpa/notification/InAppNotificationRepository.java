package dev.bum.ticket_service.jpa.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InAppNotificationRepository extends JpaRepository<InAppNotification, Long> {

    @Modifying
    @Query(value = """
            insert into in_app_notifications
              (recipient_user_id, explanation_id, request_round, type, title, message_preview, requested_at, source_key)
            values (:#{#notification.recipientUserId}, :#{#notification.explanationId}, :#{#notification.requestRound},
                    :#{#notification.type.name()}, :#{#notification.title}, :#{#notification.messagePreview},
                    :#{#notification.requestedAt}, :#{#notification.sourceKey})
            on conflict do nothing
            """, nativeQuery = true)
    int insertOnce(@Param("notification") InAppNotification notification);
}

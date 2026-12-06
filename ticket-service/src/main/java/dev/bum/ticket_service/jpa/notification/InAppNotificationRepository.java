package dev.bum.ticket_service.jpa.notification;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InAppNotificationRepository extends JpaRepository<InAppNotification, Long>,
        InAppNotificationQueryRepository {

    String VISIBLE_TO_USER = """
            (n.recipientUserId = :userId or (n.recipientUserId is null
                and n.type = dev.bum.common.service.ticket.notification.InAppNotificationType.NOTICE))
            """;

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from InAppNotification n where n.notificationId = :notificationId and " + VISIBLE_TO_USER)
    Optional<InAppNotification> findVisibleByIdForUpdate(
            @Param("userId") String userId, @Param("notificationId") long notificationId);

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

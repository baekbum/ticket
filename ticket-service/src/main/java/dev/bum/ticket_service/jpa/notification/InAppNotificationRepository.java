package dev.bum.ticket_service.jpa.notification;

import dev.bum.common.service.ticket.notification.InAppNotificationType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface InAppNotificationRepository extends JpaRepository<InAppNotification, Long> {

    String VISIBLE_TO_USER = """
            (n.recipientUserId = :userId or (n.recipientUserId is null
                and n.type = dev.bum.common.service.ticket.notification.InAppNotificationType.NOTICE))
            """;

    @Query(value = """
            select n.notificationId as notificationId, n.type as type,
                   n.explanationId as explanationId, n.requestRound as requestRound,
                   n.title as title, n.messagePreview as messagePreview, n.requestedAt as requestedAt,
                   case when n.recipientUserId is null then r.readAt else n.readAt end as readAt
            from InAppNotification n
            left join InAppNotificationRead r on r.notification = n and r.userId = :userId
            where
            """ + VISIBLE_TO_USER + " order by n.requestedAt desc, n.notificationId desc",
            countQuery = "select count(n) from InAppNotification n where " + VISIBLE_TO_USER)
    Page<VisibleNotification> findVisible(@Param("userId") String userId, Pageable page);

    @Query("select n.notificationId from InAppNotification n where " + VISIBLE_TO_USER + """
            and ((n.recipientUserId is not null and n.readAt is null)
                 or (n.recipientUserId is null and not exists (
                    select 1 from InAppNotificationRead r where r.notification = n and r.userId = :userId
                 )))
            """)
    List<Long> findUnreadIds(@Param("userId") String userId, Pageable page);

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

    interface VisibleNotification {
        Long getNotificationId();
        InAppNotificationType getType();
        Long getExplanationId();
        Integer getRequestRound();
        String getTitle();
        String getMessagePreview();
        Instant getRequestedAt();
        Instant getReadAt();
    }
}

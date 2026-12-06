package dev.bum.ticket_service.jpa.notification;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.ConstructorExpression;
import javax.annotation.processing.Generated;

/**
 * dev.bum.ticket_service.jpa.notification.QVisibleNotification is a Querydsl Projection type for VisibleNotification
 */
@Generated("com.querydsl.codegen.DefaultProjectionSerializer")
public class QVisibleNotification extends ConstructorExpression<VisibleNotification> {

    private static final long serialVersionUID = 823930412L;

    public QVisibleNotification(com.querydsl.core.types.Expression<Long> notificationId, com.querydsl.core.types.Expression<dev.bum.common.service.ticket.notification.InAppNotificationType> type, com.querydsl.core.types.Expression<Long> explanationId, com.querydsl.core.types.Expression<Integer> requestRound, com.querydsl.core.types.Expression<String> title, com.querydsl.core.types.Expression<String> messagePreview, com.querydsl.core.types.Expression<java.time.Instant> requestedAt, com.querydsl.core.types.Expression<java.time.Instant> readAt) {
        super(VisibleNotification.class, new Class<?>[]{long.class, dev.bum.common.service.ticket.notification.InAppNotificationType.class, long.class, int.class, String.class, String.class, java.time.Instant.class, java.time.Instant.class}, notificationId, type, explanationId, requestRound, title, messagePreview, requestedAt, readAt);
    }

}

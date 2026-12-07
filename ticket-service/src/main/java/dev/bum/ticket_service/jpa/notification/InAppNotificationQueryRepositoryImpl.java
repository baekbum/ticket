package dev.bum.ticket_service.jpa.notification;

import com.querydsl.core.types.Expression;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.common.service.ticket.notification.InAppNotificationType;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;

import java.time.Instant;
import java.util.List;

class InAppNotificationQueryRepositoryImpl implements InAppNotificationQueryRepository {

    private final QInAppNotification notification = QInAppNotification.inAppNotification;
    private final QInAppNotificationRead read = QInAppNotificationRead.inAppNotificationRead;
    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    InAppNotificationQueryRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(InAppNotification.class, notification.getMetadata()));
    }

    @Override
    public Page<VisibleNotification> findVisible(String userId, Pageable pageable) {

        BooleanExpression visible = visibleTo(userId);
        Expression<Instant> readAt = new CaseBuilder()
                .when(notification.recipientUserId.isNull()).then(read.readAt)
                .otherwise(notification.readAt);
        JPAQuery<VisibleNotification> query = queryFactory
                .select(new QVisibleNotification(
                        notification.notificationId, notification.type, notification.explanationId,
                        notification.requestRound, notification.title, notification.messagePreview,
                        notification.requestedAt, readAt
                ))
                .from(notification)
                .leftJoin(read).on(readBy(userId))
                .where(visible)
                .orderBy(notification.requestedAt.desc(), notification.notificationId.desc());

        List<VisibleNotification> content = querydsl.applyPagination(pageable, query).fetch();
        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(notification.count())
                .from(notification)
                .where(visible)
                .fetchOne());
    }

    @Override
    public List<Long> findUnreadIds(String userId, Pageable pageable) {

        BooleanExpression privateUnread = notification.recipientUserId.isNotNull().and(notification.readAt.isNull());
        BooleanExpression broadcastUnread = notification.recipientUserId.isNull().and(
                JPAExpressions.selectOne()
                        .from(read)
                        .where(readBy(userId))
                        .notExists()
        );
        JPAQuery<Long> query = queryFactory
                .select(notification.notificationId)
                .from(notification)
                .where(visibleTo(userId), privateUnread.or(broadcastUnread));

        return querydsl.applyPagination(pageable, query).fetch();
    }

    private BooleanExpression visibleTo(String userId) {

        return notification.recipientUserId.eq(userId)
                .or(notification.recipientUserId.isNull().and(notification.type.eq(InAppNotificationType.NOTICE)));
    }

    private BooleanExpression readBy(String userId) {

        return read.notification.eq(notification).and(read.userId.eq(userId));
    }
}

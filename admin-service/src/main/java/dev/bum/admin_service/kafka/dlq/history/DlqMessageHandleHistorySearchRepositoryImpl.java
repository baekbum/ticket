package dev.bum.admin_service.kafka.dlq.history;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.admin_service.kafka.dlq.dto.request.DlqMessageHandleHistoryCondRequest;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

class DlqMessageHandleHistorySearchRepositoryImpl implements DlqMessageHandleHistorySearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    DlqMessageHandleHistorySearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(DlqMessageHandleHistory.class,
                QDlqMessageHandleHistory.dlqMessageHandleHistory.getMetadata()));
    }

    @Override
    public Page<DlqMessageHandleHistory> selectByCond(DlqMessageHandleHistoryCondRequest cond, Pageable pageable) {

        QDlqMessageHandleHistory history = QDlqMessageHandleHistory.dlqMessageHandleHistory;
        BooleanBuilder conditions = new BooleanBuilder();

        if (StringUtils.hasText(cond.getDltTopic())) {
            conditions.and(history.dltTopic.eq(cond.getDltTopic()));
        }

        if (cond.getPartitionNo() != null) {
            conditions.and(history.partitionNo.eq(cond.getPartitionNo()));
        }

        if (cond.getMessageOffset() != null) {
            conditions.and(history.messageOffset.eq(cond.getMessageOffset()));
        }

        if (StringUtils.hasText(cond.getMessageKey())) {
            conditions.and(history.messageKey.like("%" + cond.getMessageKey() + "%"));
        }

        if (StringUtils.hasText(cond.getAction())) {
            conditions.and(history.action.eq(DlqMessageHandleAction.valueOf(cond.getAction())));
        }

        if (StringUtils.hasText(cond.getStatus())) {
            conditions.and(history.status.eq(DlqMessageHandleStatus.valueOf(cond.getStatus())));
        }

        if (StringUtils.hasText(cond.getOperator())) {
            conditions.and(history.operator.like("%" + cond.getOperator() + "%"));
        }

        if (cond.getPayloadModified() != null) {
            conditions.and(history.payloadModified.eq(cond.getPayloadModified()));
        }

        if (cond.getHandledFrom() != null) {
            conditions.and(history.handledAt.goe(cond.getHandledFrom()));
        }

        if (cond.getHandledTo() != null) {
            conditions.and(history.handledAt.loe(cond.getHandledTo()));
        }

        JPAQuery<DlqMessageHandleHistory> query = queryFactory
                .select(history)
                .from(history)
                .where(conditions);

        List<DlqMessageHandleHistory> content = querydsl.applyPagination(pageable, query).fetch();

        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(history.count())
                .from(history)
                .where(conditions)
                .fetchOne());
    }
}

package dev.bum.audit_service.audit;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.common.service.audit.dto.AuditLogCondRequest;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

class AuditLogSearchRepositoryImpl implements AuditLogSearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    AuditLogSearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(AuditLogEntity.class,
                QAuditLogEntity.auditLogEntity.getMetadata()));
    }

    @Override
    public Page<AuditLogEntity> selectByCond(AuditLogCondRequest cond, Pageable pageable) {

        QAuditLogEntity log = QAuditLogEntity.auditLogEntity;
        BooleanBuilder conditions = new BooleanBuilder();

        if (cond.getOccurredFrom() != null) {
            conditions.and(log.occurredAt.goe(cond.getOccurredFrom()));
        }

        if (cond.getOccurredTo() != null) {
            conditions.and(log.occurredAt.loe(cond.getOccurredTo()));
        }

        if (StringUtils.hasText(cond.getServiceName())) {
            conditions.and(log.serviceName.eq(cond.getServiceName()));
        }

        if (StringUtils.hasText(cond.getActorType())) {
            conditions.and(log.actorType.eq(cond.getActorType()));
        }

        if (StringUtils.hasText(cond.getActorId())) {
            conditions.and(log.actorId.like("%" + cond.getActorId() + "%"));
        }

        if (StringUtils.hasText(cond.getActorName())) {
            conditions.and(log.actorName.like("%" + cond.getActorName() + "%"));
        }

        if (StringUtils.hasText(cond.getAction())) {
            conditions.and(log.action.like("%" + cond.getAction() + "%"));
        }

        if (StringUtils.hasText(cond.getTargetType())) {
            conditions.and(log.targetType.eq(cond.getTargetType()));
        }

        if (StringUtils.hasText(cond.getTargetId())) {
            conditions.and(log.targetId.like("%" + cond.getTargetId() + "%"));
        }

        if (StringUtils.hasText(cond.getResult())) {
            conditions.and(log.result.eq(cond.getResult()));
        }

        if (StringUtils.hasText(cond.getRequestId())) {
            conditions.and(log.requestId.eq(cond.getRequestId()));
        }

        if (StringUtils.hasText(cond.getTraceId())) {
            conditions.and(log.traceId.eq(cond.getTraceId()));
        }

        JPAQuery<AuditLogEntity> query = queryFactory
                .select(log)
                .from(log)
                .where(conditions);

        List<AuditLogEntity> content = querydsl.applyPagination(pageable, query).fetch();

        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(log.count())
                .from(log)
                .where(conditions)
                .fetchOne());
    }
}

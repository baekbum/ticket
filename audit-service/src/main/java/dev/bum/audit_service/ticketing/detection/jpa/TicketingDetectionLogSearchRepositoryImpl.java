package dev.bum.audit_service.ticketing.detection.jpa;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.common.service.audit.dto.TicketingDetectionLogCondRequest;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;

class TicketingDetectionLogSearchRepositoryImpl implements TicketingDetectionLogSearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    TicketingDetectionLogSearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(TicketingDetectionLogEntity.class,
                QTicketingDetectionLogEntity.ticketingDetectionLogEntity.getMetadata()));
    }

    @Override
    public Page<TicketingDetectionLogEntity> selectByCond(TicketingDetectionLogCondRequest cond, Pageable pageable) {

        QTicketingDetectionLogEntity log = QTicketingDetectionLogEntity.ticketingDetectionLogEntity;
        BooleanBuilder conditions = new BooleanBuilder();

        if (cond.eventId() != null) {
            conditions.and(log.eventId.eq(cond.eventId()));
        }
        if (StringUtils.hasText(cond.userId())) {
            conditions.and(log.userId.eq(cond.userId().strip()));
        }
        if (StringUtils.hasText(cond.sessionKeyHash())) {
            conditions.and(log.sessionKeyHash.eq(cond.sessionKeyHash().strip().toLowerCase(Locale.ROOT)));
        }
        if (cond.detectionType() != null) {
            conditions.and(log.detectionType.eq(cond.detectionType()));
        }
        if (cond.occurredFrom() != null) {
            conditions.and(log.occurredAt.goe(cond.occurredFrom()));
        }
        if (cond.occurredTo() != null) {
            conditions.and(log.occurredAt.loe(cond.occurredTo()));
        }

        JPAQuery<TicketingDetectionLogEntity> query = queryFactory
                .select(log)
                .from(log)
                .where(conditions);

        List<TicketingDetectionLogEntity> content = querydsl.applyPagination(pageable, query).fetch();

        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(log.count())
                .from(log)
                .where(conditions)
                .fetchOne());
    }
}

package dev.bum.audit_service.ticketing.explanation.jpa;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Status;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

class TicketingExplanationSearchRepositoryImpl implements TicketingExplanationSearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    TicketingExplanationSearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(TicketingExplanationEntity.class,
                QTicketingExplanationEntity.ticketingExplanationEntity.getMetadata()));
    }

    @Override
    public Page<TicketingExplanationEntity> selectByCond(Long eventId, String userId, Status status, Pageable pageable) {

        QTicketingExplanationEntity explanation = QTicketingExplanationEntity.ticketingExplanationEntity;
        BooleanBuilder conditions = new BooleanBuilder();

        if (eventId != null) conditions.and(explanation.detectionLog.eventId.eq(eventId));

        if (StringUtils.hasText(userId)) conditions.and(explanation.detectionLog.userId.eq(userId.strip()));

        if (status != null) conditions.and(explanation.status.eq(status));

        return findPage(conditions, pageable);
    }

    @Override
    public Page<TicketingExplanationEntity> selectMine(String userId, Pageable pageable) {

        QTicketingExplanationEntity explanation = QTicketingExplanationEntity.ticketingExplanationEntity;
        Predicate conditions = explanation.detectionLog.userId.eq(userId).and(explanation.explanationRequestedAt.isNotNull());

        return findPage(conditions, pageable);
    }

    private Page<TicketingExplanationEntity> findPage(Predicate conditions, Pageable pageable) {

        QTicketingExplanationEntity explanation = QTicketingExplanationEntity.ticketingExplanationEntity;
        JPAQuery<TicketingExplanationEntity> query = queryFactory
                .select(explanation)
                .from(explanation)
                .leftJoin(explanation.detectionLog).fetchJoin()
                .where(conditions);

        List<TicketingExplanationEntity> content = querydsl.applyPagination(pageable, query).fetch();

        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(explanation.count())
                .from(explanation)
                .where(conditions)
                .fetchOne());
    }
}

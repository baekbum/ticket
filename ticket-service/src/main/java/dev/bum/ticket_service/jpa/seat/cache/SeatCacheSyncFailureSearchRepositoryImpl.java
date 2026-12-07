package dev.bum.ticket_service.jpa.seat.cache;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.common.service.ticket.seat.dto.SeatCacheSyncFailureCondRequest;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

class SeatCacheSyncFailureSearchRepositoryImpl implements SeatCacheSyncFailureSearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    SeatCacheSyncFailureSearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(SeatCacheSyncFailure.class,
                QSeatCacheSyncFailure.seatCacheSyncFailure.getMetadata()));
    }

    @Override
    public Page<SeatCacheSyncFailure> selectByCond(SeatCacheSyncFailureCondRequest cond, Pageable pageable) {

        QSeatCacheSyncFailure failure = QSeatCacheSyncFailure.seatCacheSyncFailure;
        BooleanBuilder conditions = new BooleanBuilder();

        if (StringUtils.hasText(cond.getOperation())) {
            conditions.and(failure.operation.eq(cond.getOperation()));
        }

        if (StringUtils.hasText(cond.getKeyPrefix())) {
            conditions.and(failure.keyPrefix.eq(cond.getKeyPrefix()));
        }

        if (StringUtils.hasText(cond.getStatus())) {
            conditions.and(failure.status.eq(SeatCacheSyncFailureStatus.valueOf(cond.getStatus())));
        }

        JPAQuery<SeatCacheSyncFailure> query = queryFactory
                .select(failure)
                .from(failure)
                .where(conditions);

        List<SeatCacheSyncFailure> content = querydsl.applyPagination(pageable, query).fetch();

        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(failure.count())
                .from(failure)
                .where(conditions)
                .fetchOne());
    }
}

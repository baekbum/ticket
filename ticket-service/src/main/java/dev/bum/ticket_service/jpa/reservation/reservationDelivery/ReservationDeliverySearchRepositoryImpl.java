package dev.bum.ticket_service.jpa.reservation.reservationDelivery;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.common.service.ticket.reservation.dto.ReservationDeliveryCondRequest;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

class ReservationDeliverySearchRepositoryImpl implements ReservationDeliverySearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    ReservationDeliverySearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(ReservationDelivery.class,
                QReservationDelivery.reservationDelivery.getMetadata()));
    }

    @Override
    public Page<ReservationDelivery> selectByCond(ReservationDeliveryCondRequest cond, Pageable pageable) {

        QReservationDelivery delivery = QReservationDelivery.reservationDelivery;
        BooleanBuilder conditions = new BooleanBuilder();

        if (cond.getReservationId() != null && cond.getReservationId() > 0) {
            conditions.and(delivery.reservation.reservationId.eq(cond.getReservationId()));
        }

        if (StringUtils.hasText(cond.getUserId())) {
            conditions.and(delivery.reservation.userId.like("%" + cond.getUserId() + "%"));
        }

        if (cond.getStatus() != null) {
            conditions.and(delivery.status.eq(cond.getStatus()));
        }

        JPAQuery<ReservationDelivery> query = queryFactory
                .select(delivery)
                .from(delivery)
                .leftJoin(delivery.reservation).fetchJoin()
                .where(conditions);

        List<ReservationDelivery> content = querydsl.applyPagination(pageable, query).fetch();

        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(delivery.count())
                .from(delivery)
                .where(conditions)
                .fetchOne());
    }
}

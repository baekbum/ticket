package dev.bum.ticket_service.jpa.payment.refund;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.common.service.ticket.payment.dto.PaymentRefundProcessCondRequest;
import dev.bum.ticket_service.jpa.payment.payment.QPayment;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

class PaymentRefundProcessSearchRepositoryImpl implements PaymentRefundProcessSearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    PaymentRefundProcessSearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(PaymentRefundProcess.class,
                QPaymentRefundProcess.paymentRefundProcess.getMetadata()));
    }

    @Override
    public Page<PaymentRefundProcess> selectByCond(PaymentRefundProcessCondRequest cond, Pageable pageable) {

        QPaymentRefundProcess process = QPaymentRefundProcess.paymentRefundProcess;
        QPaymentRefund refund = QPaymentRefund.paymentRefund;
        QPayment payment = QPayment.payment;
        BooleanBuilder conditions = new BooleanBuilder();

        if (cond.getPaymentRefundProcessId() != null && cond.getPaymentRefundProcessId() > 0) {
            conditions.and(process.paymentRefundProcessId.eq(cond.getPaymentRefundProcessId()));
        }

        if (cond.getReservationId() != null && cond.getReservationId() > 0) {
            conditions.and(payment.reservation.reservationId.eq(cond.getReservationId()));
        }

        if (cond.getPaymentId() != null && cond.getPaymentId() > 0) {
            conditions.and(payment.paymentId.eq(cond.getPaymentId()));
        }

        if (StringUtils.hasText(cond.getPaymentNo())) {
            conditions.and(payment.paymentNo.like("%" + cond.getPaymentNo() + "%"));
        }

        if (cond.getMethod() != null) {
            conditions.and(payment.method.eq(cond.getMethod()));
        }

        if (StringUtils.hasText(cond.getStatus())) {
            conditions.and(process.status.eq(PaymentRefundProcessStatus.valueOf(cond.getStatus())));
        } else if (cond.getStatuses() != null && !cond.getStatuses().isEmpty()) {
            conditions.and(process.status.in(cond.getStatuses().stream()
                    .map(PaymentRefundProcessStatus::valueOf)
                    .toList()));
        }

        JPAQuery<PaymentRefundProcess> query = queryFactory
                .select(process)
                .from(process)
                .leftJoin(process.refund, refund).fetchJoin()
                .leftJoin(refund.payment, payment).fetchJoin()
                .leftJoin(payment.reservation).fetchJoin()
                .where(conditions);

        List<PaymentRefundProcess> content = querydsl.applyPagination(pageable, query).fetch();

        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(process.count())
                .from(process)
                .leftJoin(process.refund, refund)
                .leftJoin(refund.payment, payment)
                .where(conditions)
                .fetchOne());
    }
}

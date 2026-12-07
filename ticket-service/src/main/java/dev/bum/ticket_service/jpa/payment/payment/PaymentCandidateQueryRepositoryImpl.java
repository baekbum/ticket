package dev.bum.ticket_service.jpa.payment.payment;

import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.DateTimeExpression;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.common.service.ticket.payment.enums.PaymentMethod;
import dev.bum.common.service.ticket.payment.enums.PaymentStatus;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

class PaymentCandidateQueryRepositoryImpl implements PaymentCandidateQueryRepository {

    private final QPayment payment = QPayment.payment;
    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    PaymentCandidateQueryRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(Payment.class, payment.getMetadata()));
    }

    @Override
    public List<Long> findDepositReminderCandidateIds(
            Long afterId, PaymentMethod method, PaymentStatus status, LocalDateTime now, LocalDateTime endOfDay,
            Pageable pageable
    ) {

        DateTimeExpression<LocalDateTime> expiresAt = payment.gatewayExpiresAt.coalesce(payment.expiresAt);
        JPAQuery<Long> query = queryFactory
                .select(payment.paymentId)
                .from(payment)
                .where(payment.paymentId.gt(afterId), payment.method.eq(method), payment.status.eq(status),
                        expiresAt.gt(now), expiresAt.lt(endOfDay))
                .orderBy(payment.paymentId.asc());

        return querydsl.applyPagination(pageable, query).fetch();
    }

    @Override
    public List<Long> findGatewayExpirationCandidateIds(
            LocalDateTime now, Long afterId, PaymentMethod method, Collection<PaymentStatus> statuses, Pageable pageable
    ) {

        // 기한은 후보를 고르는 데 사용한다. 실제 만료는 PG의 확정 상태를 확인한 후 처리한다.
        JPAQuery<Long> query = queryFactory
                .select(payment.paymentId)
                .from(payment)
                .where(payment.paymentId.gt(afterId), payment.gatewayBankCompany.isNotNull(),
                        payment.method.eq(method), payment.status.in(statuses), payment.gatewayExpiresAt.loe(now))
                .orderBy(payment.paymentId.asc());

        return querydsl.applyPagination(pageable, query).fetch();
    }

    @Override
    public List<Long> findExpiredPaymentIds(
            Collection<PaymentStatus> statuses, PaymentMethod bankTransferMethod, PaymentStatus waitingDepositStatus,
            LocalDateTime now, Pageable pageable
    ) {

        BooleanExpression gatewayManaged = payment.method.eq(bankTransferMethod)
                .and(payment.status.eq(waitingDepositStatus).or(payment.gatewayBankCompany.isNotNull()));
        JPAQuery<Long> query = queryFactory
                .select(payment.paymentId)
                .from(payment)
                .where(payment.status.in(statuses), gatewayManaged.not(),
                        payment.expiresAt.isNotNull(), payment.expiresAt.loe(now))
                .orderBy(payment.expiresAt.asc(), payment.paymentId.asc());

        return querydsl.applyPagination(pageable, query).fetch();
    }
}

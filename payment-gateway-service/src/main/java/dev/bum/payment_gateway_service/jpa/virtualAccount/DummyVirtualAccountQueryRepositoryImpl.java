package dev.bum.payment_gateway_service.jpa.virtualAccount;

import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.payment_gateway_service.jpa.outbox.BankTransferOutbox;
import dev.bum.payment_gateway_service.jpa.outbox.QBankTransferOutbox;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;

import java.time.LocalDateTime;
import java.util.List;

class DummyVirtualAccountQueryRepositoryImpl implements DummyVirtualAccountQueryRepository {

    private final QDummyVirtualAccount account = QDummyVirtualAccount.dummyVirtualAccount;
    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    DummyVirtualAccountQueryRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(DummyVirtualAccount.class, account.getMetadata()));
    }

    @Override
    public List<String> findUnnotifiedDepositIds(Pageable pageable) {

        QBankTransferOutbox outbox = QBankTransferOutbox.bankTransferOutbox;
        JPAQuery<String> query = queryFactory
                .select(account.pgPaymentId)
                .from(account)
                .where(
                        account.pgPaymentId.isNotNull(),
                        account.depositedAt.isNotNull(),
                        JPAExpressions.selectOne()
                                .from(outbox)
                                .where(outbox.pgPaymentId.eq(account.pgPaymentId),
                                        outbox.flow.eq(BankTransferOutbox.Flow.BANK_DEPOSIT))
                                .notExists()
                )
                .orderBy(account.depositedAt.asc(), account.pgPaymentId.asc());

        return querydsl.applyPagination(pageable, query).fetch();
    }

    @Override
    public List<String> findLinkedExpirationCandidates(
            LocalDateTime now, String afterId, VirtualAccountPaymentStatus status, Pageable pageable
    ) {

        JPAQuery<String> query = queryFactory
                .select(account.pgPaymentId)
                .from(account)
                .where(
                        account.pgPaymentId.isNotNull(),
                        account.pgPaymentId.gt(afterId),
                        account.status.eq(status),
                        account.expiresAt.lt(now)
                )
                .orderBy(account.pgPaymentId.asc());

        return querydsl.applyPagination(pageable, query).fetch();
    }
}

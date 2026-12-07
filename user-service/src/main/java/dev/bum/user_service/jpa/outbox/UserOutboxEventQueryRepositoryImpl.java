package dev.bum.user_service.jpa.outbox;

import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;

import java.time.LocalDateTime;
import java.util.List;

class UserOutboxEventQueryRepositoryImpl implements UserOutboxEventQueryRepository {

    private final QUserOutboxEvent event = QUserOutboxEvent.userOutboxEvent;
    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    UserOutboxEventQueryRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(UserOutboxEvent.class, event.getMetadata()));
    }

    @Override
    public List<Long> findReadyIds(UserOutboxStatus status, LocalDateTime now, Pageable pageable) {

        // 같은 회원의 이전 이벤트가 처리될 때까지 후속 이벤트의 발행을 미룬다.
        QUserOutboxEvent previous = new QUserOutboxEvent("previous");
        JPAQuery<Long> query = queryFactory
                .select(event.outboxId)
                .from(event)
                .where(
                        event.status.eq(status),
                        event.nextAttemptAt.loe(now),
                        JPAExpressions.selectOne()
                                .from(previous)
                                .where(previous.userId.eq(event.userId),
                                        previous.status.eq(status),
                                        previous.outboxId.lt(event.outboxId))
                                .notExists()
                )
                .orderBy(event.outboxId.asc());

        return querydsl.applyPagination(pageable, query).fetch();
    }
}

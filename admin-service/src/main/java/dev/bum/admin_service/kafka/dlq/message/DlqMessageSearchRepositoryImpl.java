package dev.bum.admin_service.kafka.dlq.message;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;

import java.util.List;

class DlqMessageSearchRepositoryImpl implements DlqMessageSearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    DlqMessageSearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(DlqMessage.class,
                QDlqMessage.dlqMessage.getMetadata()));
    }

    @Override
    public List<DlqMessage> selectByCond(String dltTopic, Integer partition, Long fromOffset, DlqMessageStatus status, Pageable pageable) {

        QDlqMessage message = QDlqMessage.dlqMessage;
        BooleanBuilder conditions = new BooleanBuilder(message.dltTopic.eq(dltTopic));

        if (partition != null) conditions.and(message.partitionNo.eq(partition));

        if (fromOffset != null) conditions.and(message.messageOffset.goe(fromOffset));

        if (status != null) conditions.and(message.status.eq(status));

        JPAQuery<DlqMessage> query = queryFactory
                .select(message)
                .from(message)
                .where(conditions);

        return querydsl.applyPagination(pageable, query).fetch();
    }
}

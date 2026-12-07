package dev.bum.audit_service.login;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.common.service.audit.dto.LoginLogCondRequest;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

class LoginLogSearchRepositoryImpl implements LoginLogSearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    LoginLogSearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(LoginLogEntity.class,
                QLoginLogEntity.loginLogEntity.getMetadata()));
    }

    @Override
    public Page<LoginLogEntity> selectByCond(LoginLogCondRequest cond, Pageable pageable) {

        QLoginLogEntity log = QLoginLogEntity.loginLogEntity;
        BooleanBuilder conditions = new BooleanBuilder();

        if (cond.getOccurredFrom() != null) {
            conditions.and(log.occurredAt.goe(cond.getOccurredFrom()));
        }

        if (cond.getOccurredTo() != null) {
            conditions.and(log.occurredAt.loe(cond.getOccurredTo()));
        }

        if (cond.getAuthId() != null) {
            conditions.and(log.authId.eq(cond.getAuthId()));
        }

        if (StringUtils.hasText(cond.getLoginId())) {
            conditions.and(log.loginId.lower().like("%" + cond.getLoginId().toLowerCase(Locale.ROOT) + "%"));
        }

        if (StringUtils.hasText(cond.getResult())) {
            conditions.and(log.result.eq(LoginResult.valueOf(cond.getResult().toUpperCase())));
        }

        if (StringUtils.hasText(cond.getAuthMethod())) {
            conditions.and(log.authMethod.eq(LoginAuthMethod.valueOf(cond.getAuthMethod().toUpperCase())));
        }

        if (StringUtils.hasText(cond.getIpAddress())) {
            conditions.and(log.ipAddress.like("%" + cond.getIpAddress() + "%"));
        }

        if (StringUtils.hasText(cond.getRequestId())) {
            conditions.and(log.requestId.eq(cond.getRequestId()));
        }

        if (StringUtils.hasText(cond.getTraceId())) {
            conditions.and(log.traceId.eq(cond.getTraceId()));
        }

        return findPage(conditions, pageable);
    }

    @Override
    public Page<LoginLogEntity> selectMine(String normalizedLoginId, LocalDateTime occurredFrom, Pageable pageable) {

        QLoginLogEntity log = QLoginLogEntity.loginLogEntity;
        Predicate mine = log.loginId.lower().eq(normalizedLoginId).and(log.occurredAt.goe(occurredFrom));

        return findPage(mine, pageable);
    }

    private Page<LoginLogEntity> findPage(Predicate conditions, Pageable pageable) {

        QLoginLogEntity log = QLoginLogEntity.loginLogEntity;
        JPAQuery<LoginLogEntity> query = queryFactory
                .select(log)
                .from(log)
                .where(conditions);

        List<LoginLogEntity> content = querydsl.applyPagination(pageable, query).fetch();

        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(log.count())
                .from(log)
                .where(conditions)
                .fetchOne());
    }
}

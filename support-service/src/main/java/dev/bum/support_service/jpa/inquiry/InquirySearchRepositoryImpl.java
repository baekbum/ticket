package dev.bum.support_service.jpa.inquiry;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import dev.bum.common.service.support.inquiry.enums.InquiryCategory;
import dev.bum.common.service.support.inquiry.enums.InquiryStatus;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.Querydsl;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

class InquirySearchRepositoryImpl implements InquirySearchRepository {

    private final JPAQueryFactory queryFactory;
    private final Querydsl querydsl;

    InquirySearchRepositoryImpl(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
        this.querydsl = new Querydsl(entityManager, new PathBuilder<>(Inquiry.class,
                QInquiry.inquiry.getMetadata()));
    }

    @Override
    public Page<Inquiry> selectByCond(InquiryStatus status, InquiryCategory category, String keyword, Pageable pageable) {

        QInquiry inquiry = QInquiry.inquiry;
        BooleanBuilder conditions = new BooleanBuilder();
        if (status != null) {
            conditions.and(inquiry.status.eq(status));
        }
        if (category != null) {
            conditions.and(inquiry.category.eq(category));
        }
        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            conditions.and(inquiry.title.lower().like(pattern)
                    .or(inquiry.content.lower().like(pattern))
                    .or(inquiry.requesterId.lower().like(pattern)));
        }

        JPAQuery<Inquiry> query = queryFactory
                .select(inquiry)
                .from(inquiry)
                .where(conditions);

        List<Inquiry> content = querydsl.applyPagination(pageable, query).fetch();

        return PageableExecutionUtils.getPage(content, pageable, () -> queryFactory
                .select(inquiry.count())
                .from(inquiry)
                .where(conditions)
                .fetchOne());
    }
}

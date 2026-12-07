package dev.bum.payment_gateway_service.jpa.card;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QDummyCard is a Querydsl query type for DummyCard
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QDummyCard extends EntityPathBase<DummyCard> {

    private static final long serialVersionUID = -2103741625L;

    public static final QDummyCard dummyCard = new QDummyCard("dummyCard");

    public final BooleanPath active = createBoolean("active");

    public final EnumPath<dev.bum.common.service.ticket.payment.enums.CardCompany> cardCompany = createEnum("cardCompany", dev.bum.common.service.ticket.payment.enums.CardCompany.class);

    public final StringPath cardNumberHash = createString("cardNumberHash");

    public final StringPath cardNumberLast4 = createString("cardNumberLast4");

    public final StringPath cardPasswordHash = createString("cardPasswordHash");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final NumberPath<java.math.BigDecimal> currentMonthUsedAmount = createNumber("currentMonthUsedAmount", java.math.BigDecimal.class);

    public final StringPath customerName = createString("customerName");

    public final StringPath cvcHash = createString("cvcHash");

    public final NumberPath<Long> dummyCardId = createNumber("dummyCardId", Long.class);

    public final DatePath<java.time.LocalDate> expiresAt = createDate("expiresAt", java.time.LocalDate.class);

    public final DatePath<java.time.LocalDate> issuedAt = createDate("issuedAt", java.time.LocalDate.class);

    public final NumberPath<java.math.BigDecimal> limitAmount = createNumber("limitAmount", java.math.BigDecimal.class);

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public final StringPath userId = createString("userId");

    public QDummyCard(String variable) {
        super(DummyCard.class, forVariable(variable));
    }

    public QDummyCard(Path<? extends DummyCard> path) {
        super(path.getType(), path.getMetadata());
    }

    public QDummyCard(PathMetadata metadata) {
        super(DummyCard.class, metadata);
    }

}

package dev.bum.payment_gateway_service.jpa.card;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QDummyCardPaymentHistory is a Querydsl query type for DummyCardPaymentHistory
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QDummyCardPaymentHistory extends EntityPathBase<DummyCardPaymentHistory> {

    private static final long serialVersionUID = -1809936683L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QDummyCardPaymentHistory dummyCardPaymentHistory = new QDummyCardPaymentHistory("dummyCardPaymentHistory");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final DateTimePath<java.time.LocalDateTime> approvedAt = createDateTime("approvedAt", java.time.LocalDateTime.class);

    public final EnumPath<dev.bum.common.service.ticket.payment.enums.CardCompany> cardCompany = createEnum("cardCompany", dev.bum.common.service.ticket.payment.enums.CardCompany.class);

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final QDummyCard dummyCard;

    public final StringPath failureReason = createString("failureReason");

    public final NumberPath<Long> historyId = createNumber("historyId", Long.class);

    public final StringPath maskedCardNumber = createString("maskedCardNumber");

    public final StringPath paymentNo = createString("paymentNo");

    public final StringPath pgPaymentId = createString("pgPaymentId");

    public final NumberPath<java.math.BigDecimal> refundedAmount = createNumber("refundedAmount", java.math.BigDecimal.class);

    public final EnumPath<CardPaymentHistoryStatus> status = createEnum("status", CardPaymentHistoryStatus.class);

    public final StringPath transactionId = createString("transactionId");

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public final StringPath userId = createString("userId");

    public QDummyCardPaymentHistory(String variable) {
        this(DummyCardPaymentHistory.class, forVariable(variable), INITS);
    }

    public QDummyCardPaymentHistory(Path<? extends DummyCardPaymentHistory> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QDummyCardPaymentHistory(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QDummyCardPaymentHistory(PathMetadata metadata, PathInits inits) {
        this(DummyCardPaymentHistory.class, metadata, inits);
    }

    public QDummyCardPaymentHistory(Class<? extends DummyCardPaymentHistory> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.dummyCard = inits.isInitialized("dummyCard") ? new QDummyCard(forProperty("dummyCard")) : null;
    }

}

package dev.bum.payment_gateway_service.jpa.card;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QCardPaymentRefund is a Querydsl query type for CardPaymentRefund
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QCardPaymentRefund extends EntityPathBase<CardPaymentRefund> {

    private static final long serialVersionUID = 431834205L;

    public static final QCardPaymentRefund cardPaymentRefund = new QCardPaymentRefund("cardPaymentRefund");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final DateTimePath<java.time.LocalDateTime> completedAt = createDateTime("completedAt", java.time.LocalDateTime.class);

    public final StringPath pgPaymentId = createString("pgPaymentId");

    public final NumberPath<Long> refundId = createNumber("refundId", Long.class);

    public final StringPath refundRequestId = createString("refundRequestId");

    public final StringPath requestHash = createString("requestHash");

    public final StringPath status = createString("status");

    public QCardPaymentRefund(String variable) {
        super(CardPaymentRefund.class, forVariable(variable));
    }

    public QCardPaymentRefund(Path<? extends CardPaymentRefund> path) {
        super(path.getType(), path.getMetadata());
    }

    public QCardPaymentRefund(PathMetadata metadata) {
        super(CardPaymentRefund.class, metadata);
    }

}

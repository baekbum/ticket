package dev.bum.payment_gateway_service.jpa.gateway;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QGatewayCardNotification is a Querydsl query type for GatewayCardNotification
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QGatewayCardNotification extends EntityPathBase<GatewayCardNotification> {

    private static final long serialVersionUID = 643211112L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QGatewayCardNotification gatewayCardNotification = new QGatewayCardNotification("gatewayCardNotification");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final DateTimePath<java.time.LocalDateTime> approvedAt = createDateTime("approvedAt", java.time.LocalDateTime.class);

    public final NumberPath<Integer> attempt = createNumber("attempt", Integer.class);

    public final StringPath buyerReference = createString("buyerReference");

    public final EnumPath<dev.bum.common.service.ticket.payment.enums.CardCompany> cardCompany = createEnum("cardCompany", dev.bum.common.service.ticket.payment.enums.CardCompany.class);

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final DateTimePath<java.time.LocalDateTime> deliveredAt = createDateTime("deliveredAt", java.time.LocalDateTime.class);

    public final StringPath eventId = createString("eventId");

    public final StringPath lastErrorType = createString("lastErrorType");

    public final DateTimePath<java.time.LocalDateTime> leaseUntil = createDateTime("leaseUntil", java.time.LocalDateTime.class);

    public final StringPath maskedCardNumber = createString("maskedCardNumber");

    public final NumberPath<Long> merchantId = createNumber("merchantId", Long.class);

    public final StringPath merchantPaymentNo = createString("merchantPaymentNo");

    public final DateTimePath<java.time.LocalDateTime> nextAttemptAt = createDateTime("nextAttemptAt", java.time.LocalDateTime.class);

    public final StringPath notificationContract = createString("notificationContract");

    public final NumberPath<Long> notificationId = createNumber("notificationId", Long.class);

    public final StringPath notificationTargetKey = createString("notificationTargetKey");

    public final StringPath outcome = createString("outcome");

    public final QGatewayPayment payment;

    public final StringPath status = createString("status");

    public final StringPath transactionId = createString("transactionId");

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public QGatewayCardNotification(String variable) {
        this(GatewayCardNotification.class, forVariable(variable), INITS);
    }

    public QGatewayCardNotification(Path<? extends GatewayCardNotification> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QGatewayCardNotification(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QGatewayCardNotification(PathMetadata metadata, PathInits inits) {
        this(GatewayCardNotification.class, metadata, inits);
    }

    public QGatewayCardNotification(Class<? extends GatewayCardNotification> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.payment = inits.isInitialized("payment") ? new QGatewayPayment(forProperty("payment"), inits.get("payment")) : null;
    }

}

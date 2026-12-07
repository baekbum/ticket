package dev.bum.payment_gateway_service.jpa.gateway;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QGatewayBankNotification is a Querydsl query type for GatewayBankNotification
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QGatewayBankNotification extends EntityPathBase<GatewayBankNotification> {

    private static final long serialVersionUID = 1122158740L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QGatewayBankNotification gatewayBankNotification = new QGatewayBankNotification("gatewayBankNotification");

    public final StringPath accountNumber = createString("accountNumber");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final NumberPath<Integer> attempt = createNumber("attempt", Integer.class);

    public final EnumPath<dev.bum.common.service.ticket.payment.enums.BankCompany> bankCompany = createEnum("bankCompany", dev.bum.common.service.ticket.payment.enums.BankCompany.class);

    public final StringPath buyerReference = createString("buyerReference");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final DateTimePath<java.time.LocalDateTime> deliveredAt = createDateTime("deliveredAt", java.time.LocalDateTime.class);

    public final DateTimePath<java.time.LocalDateTime> depositedAt = createDateTime("depositedAt", java.time.LocalDateTime.class);

    public final StringPath depositorName = createString("depositorName");

    public final StringPath eventId = createString("eventId");

    public final StringPath lastErrorType = createString("lastErrorType");

    public final DateTimePath<java.time.LocalDateTime> leaseUntil = createDateTime("leaseUntil", java.time.LocalDateTime.class);

    public final NumberPath<Long> merchantId = createNumber("merchantId", Long.class);

    public final StringPath merchantPaymentNo = createString("merchantPaymentNo");

    public final DateTimePath<java.time.LocalDateTime> nextAttemptAt = createDateTime("nextAttemptAt", java.time.LocalDateTime.class);

    public final StringPath notificationContract = createString("notificationContract");

    public final NumberPath<Long> notificationId = createNumber("notificationId", Long.class);

    public final StringPath notificationTargetKey = createString("notificationTargetKey");

    public final StringPath outcome = createString("outcome");

    public final QGatewayPayment payment;

    public final StringPath status = createString("status");

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public QGatewayBankNotification(String variable) {
        this(GatewayBankNotification.class, forVariable(variable), INITS);
    }

    public QGatewayBankNotification(Path<? extends GatewayBankNotification> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QGatewayBankNotification(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QGatewayBankNotification(PathMetadata metadata, PathInits inits) {
        this(GatewayBankNotification.class, metadata, inits);
    }

    public QGatewayBankNotification(Class<? extends GatewayBankNotification> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.payment = inits.isInitialized("payment") ? new QGatewayPayment(forProperty("payment"), inits.get("payment")) : null;
    }

}

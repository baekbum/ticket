package dev.bum.payment_gateway_service.jpa.gateway;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QGatewayBankRefund is a Querydsl query type for GatewayBankRefund
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QGatewayBankRefund extends EntityPathBase<GatewayBankRefund> {

    private static final long serialVersionUID = 740250081L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QGatewayBankRefund gatewayBankRefund = new QGatewayBankRefund("gatewayBankRefund");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final DateTimePath<java.time.LocalDateTime> completedAt = createDateTime("completedAt", java.time.LocalDateTime.class);

    public final QGatewayPayment payment;

    public final NumberPath<Long> refundId = createNumber("refundId", Long.class);

    public final StringPath refundRequestId = createString("refundRequestId");

    public final StringPath requestHash = createString("requestHash");

    public final StringPath status = createString("status");

    public QGatewayBankRefund(String variable) {
        this(GatewayBankRefund.class, forVariable(variable), INITS);
    }

    public QGatewayBankRefund(Path<? extends GatewayBankRefund> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QGatewayBankRefund(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QGatewayBankRefund(PathMetadata metadata, PathInits inits) {
        this(GatewayBankRefund.class, metadata, inits);
    }

    public QGatewayBankRefund(Class<? extends GatewayBankRefund> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.payment = inits.isInitialized("payment") ? new QGatewayPayment(forProperty("payment"), inits.get("payment")) : null;
    }

}

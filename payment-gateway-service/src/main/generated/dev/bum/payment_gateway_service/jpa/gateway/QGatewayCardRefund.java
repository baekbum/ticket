package dev.bum.payment_gateway_service.jpa.gateway;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QGatewayCardRefund is a Querydsl query type for GatewayCardRefund
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QGatewayCardRefund extends EntityPathBase<GatewayCardRefund> {

    private static final long serialVersionUID = 1302452149L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QGatewayCardRefund gatewayCardRefund = new QGatewayCardRefund("gatewayCardRefund");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final DateTimePath<java.time.LocalDateTime> completedAt = createDateTime("completedAt", java.time.LocalDateTime.class);

    public final QGatewayPayment payment;

    public final NumberPath<Long> refundId = createNumber("refundId", Long.class);

    public final StringPath refundRequestId = createString("refundRequestId");

    public final StringPath requestHash = createString("requestHash");

    public final StringPath status = createString("status");

    public QGatewayCardRefund(String variable) {
        this(GatewayCardRefund.class, forVariable(variable), INITS);
    }

    public QGatewayCardRefund(Path<? extends GatewayCardRefund> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QGatewayCardRefund(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QGatewayCardRefund(PathMetadata metadata, PathInits inits) {
        this(GatewayCardRefund.class, metadata, inits);
    }

    public QGatewayCardRefund(Class<? extends GatewayCardRefund> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.payment = inits.isInitialized("payment") ? new QGatewayPayment(forProperty("payment"), inits.get("payment")) : null;
    }

}

package dev.bum.payment_gateway_service.jpa.gateway;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QGatewayPaymentHistory is a Querydsl query type for GatewayPaymentHistory
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QGatewayPaymentHistory extends EntityPathBase<GatewayPaymentHistory> {

    private static final long serialVersionUID = 288548411L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QGatewayPaymentHistory gatewayPaymentHistory = new QGatewayPaymentHistory("gatewayPaymentHistory");

    public final EnumPath<GatewayPaymentStatus> afterStatus = createEnum("afterStatus", GatewayPaymentStatus.class);

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final EnumPath<GatewayPaymentStatus> beforeStatus = createEnum("beforeStatus", GatewayPaymentStatus.class);

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final MapPath<String, Object, SimplePath<Object>> details = this.<String, Object, SimplePath<Object>>createMap("details", String.class, Object.class, SimplePath.class);

    public final NumberPath<Long> historyId = createNumber("historyId", Long.class);

    public final DateTimePath<java.time.LocalDateTime> occurredAt = createDateTime("occurredAt", java.time.LocalDateTime.class);

    public final StringPath operationKey = createString("operationKey");

    public final EnumPath<GatewayPaymentOperation> operationType = createEnum("operationType", GatewayPaymentOperation.class);

    public final QGatewayPayment payment;

    public final StringPath requestHash = createString("requestHash");

    public QGatewayPaymentHistory(String variable) {
        this(GatewayPaymentHistory.class, forVariable(variable), INITS);
    }

    public QGatewayPaymentHistory(Path<? extends GatewayPaymentHistory> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QGatewayPaymentHistory(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QGatewayPaymentHistory(PathMetadata metadata, PathInits inits) {
        this(GatewayPaymentHistory.class, metadata, inits);
    }

    public QGatewayPaymentHistory(Class<? extends GatewayPaymentHistory> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.payment = inits.isInitialized("payment") ? new QGatewayPayment(forProperty("payment"), inits.get("payment")) : null;
    }

}

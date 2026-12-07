package dev.bum.payment_gateway_service.jpa.gateway;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QGatewayPayment is a Querydsl query type for GatewayPayment
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QGatewayPayment extends EntityPathBase<GatewayPayment> {

    private static final long serialVersionUID = 626784281L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QGatewayPayment gatewayPayment = new QGatewayPayment("gatewayPayment");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final EnumPath<dev.bum.common.service.ticket.payment.enums.BankCompany> bankCompany = createEnum("bankCompany", dev.bum.common.service.ticket.payment.enums.BankCompany.class);

    public final StringPath buyerReference = createString("buyerReference");

    public final DateTimePath<java.time.LocalDateTime> cancelledAt = createDateTime("cancelledAt", java.time.LocalDateTime.class);

    public final EnumPath<dev.bum.common.service.ticket.payment.enums.CardCompany> cardCompany = createEnum("cardCompany", dev.bum.common.service.ticket.payment.enums.CardCompany.class);

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final StringPath creationRequestHash = createString("creationRequestHash");

    public final DateTimePath<java.time.LocalDateTime> expiresAt = createDateTime("expiresAt", java.time.LocalDateTime.class);

    public final dev.bum.payment_gateway_service.jpa.merchant.QMerchant merchant;

    public final StringPath merchantPaymentNo = createString("merchantPaymentNo");

    public final NumberPath<Integer> methodRevision = createNumber("methodRevision", Integer.class);

    public final DateTimePath<java.time.LocalDateTime> paidAt = createDateTime("paidAt", java.time.LocalDateTime.class);

    public final EnumPath<dev.bum.common.service.ticket.payment.enums.PaymentMethod> paymentMethod = createEnum("paymentMethod", dev.bum.common.service.ticket.payment.enums.PaymentMethod.class);

    public final StringPath pgPaymentId = createString("pgPaymentId");

    public final NumberPath<java.math.BigDecimal> refundedAmount = createNumber("refundedAmount", java.math.BigDecimal.class);

    public final EnumPath<GatewayPaymentStatus> status = createEnum("status", GatewayPaymentStatus.class);

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public final NumberPath<Long> version = createNumber("version", Long.class);

    public QGatewayPayment(String variable) {
        this(GatewayPayment.class, forVariable(variable), INITS);
    }

    public QGatewayPayment(Path<? extends GatewayPayment> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QGatewayPayment(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QGatewayPayment(PathMetadata metadata, PathInits inits) {
        this(GatewayPayment.class, metadata, inits);
    }

    public QGatewayPayment(Class<? extends GatewayPayment> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.merchant = inits.isInitialized("merchant") ? new dev.bum.payment_gateway_service.jpa.merchant.QMerchant(forProperty("merchant")) : null;
    }

}

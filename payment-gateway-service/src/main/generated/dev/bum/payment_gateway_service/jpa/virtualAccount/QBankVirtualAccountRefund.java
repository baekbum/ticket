package dev.bum.payment_gateway_service.jpa.virtualAccount;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QBankVirtualAccountRefund is a Querydsl query type for BankVirtualAccountRefund
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QBankVirtualAccountRefund extends EntityPathBase<BankVirtualAccountRefund> {

    private static final long serialVersionUID = -564142411L;

    public static final QBankVirtualAccountRefund bankVirtualAccountRefund = new QBankVirtualAccountRefund("bankVirtualAccountRefund");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final DateTimePath<java.time.LocalDateTime> completedAt = createDateTime("completedAt", java.time.LocalDateTime.class);

    public final StringPath pgPaymentId = createString("pgPaymentId");

    public final NumberPath<Long> refundId = createNumber("refundId", Long.class);

    public final StringPath refundRequestId = createString("refundRequestId");

    public final StringPath requestHash = createString("requestHash");

    public final StringPath status = createString("status");

    public QBankVirtualAccountRefund(String variable) {
        super(BankVirtualAccountRefund.class, forVariable(variable));
    }

    public QBankVirtualAccountRefund(Path<? extends BankVirtualAccountRefund> path) {
        super(path.getType(), path.getMetadata());
    }

    public QBankVirtualAccountRefund(PathMetadata metadata) {
        super(BankVirtualAccountRefund.class, metadata);
    }

}

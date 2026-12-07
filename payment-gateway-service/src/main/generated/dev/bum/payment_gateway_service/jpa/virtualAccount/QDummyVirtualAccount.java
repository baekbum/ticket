package dev.bum.payment_gateway_service.jpa.virtualAccount;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QDummyVirtualAccount is a Querydsl query type for DummyVirtualAccount
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QDummyVirtualAccount extends EntityPathBase<DummyVirtualAccount> {

    private static final long serialVersionUID = 1539593323L;

    public static final QDummyVirtualAccount dummyVirtualAccount = new QDummyVirtualAccount("dummyVirtualAccount");

    public final StringPath accountNumber = createString("accountNumber");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final EnumPath<dev.bum.common.service.ticket.payment.enums.BankCompany> bankCompany = createEnum("bankCompany", dev.bum.common.service.ticket.payment.enums.BankCompany.class);

    public final StringPath bankName = createString("bankName");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final DateTimePath<java.time.LocalDateTime> depositedAt = createDateTime("depositedAt", java.time.LocalDateTime.class);

    public final StringPath depositorName = createString("depositorName");

    public final DateTimePath<java.time.LocalDateTime> expiresAt = createDateTime("expiresAt", java.time.LocalDateTime.class);

    public final StringPath failureReason = createString("failureReason");

    public final StringPath paymentNo = createString("paymentNo");

    public final StringPath pgPaymentId = createString("pgPaymentId");

    public final NumberPath<java.math.BigDecimal> refundedAmount = createNumber("refundedAmount", java.math.BigDecimal.class);

    public final EnumPath<VirtualAccountPaymentStatus> status = createEnum("status", VirtualAccountPaymentStatus.class);

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public final NumberPath<Long> virtualAccountId = createNumber("virtualAccountId", Long.class);

    public QDummyVirtualAccount(String variable) {
        super(DummyVirtualAccount.class, forVariable(variable));
    }

    public QDummyVirtualAccount(Path<? extends DummyVirtualAccount> path) {
        super(path.getType(), path.getMetadata());
    }

    public QDummyVirtualAccount(PathMetadata metadata) {
        super(DummyVirtualAccount.class, metadata);
    }

}

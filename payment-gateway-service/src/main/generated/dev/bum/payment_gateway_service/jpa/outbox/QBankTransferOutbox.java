package dev.bum.payment_gateway_service.jpa.outbox;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QBankTransferOutbox is a Querydsl query type for BankTransferOutbox
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QBankTransferOutbox extends EntityPathBase<BankTransferOutbox> {

    private static final long serialVersionUID = -858713144L;

    public static final QBankTransferOutbox bankTransferOutbox = new QBankTransferOutbox("bankTransferOutbox");

    public final NumberPath<Integer> attempt = createNumber("attempt", Integer.class);

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final DateTimePath<java.time.LocalDateTime> deliveredAt = createDateTime("deliveredAt", java.time.LocalDateTime.class);

    public final StringPath eventId = createString("eventId");

    public final EnumPath<BankTransferOutbox.Flow> flow = createEnum("flow", BankTransferOutbox.Flow.class);

    public final StringPath lastErrorType = createString("lastErrorType");

    public final DateTimePath<java.time.LocalDateTime> leaseUntil = createDateTime("leaseUntil", java.time.LocalDateTime.class);

    public final DateTimePath<java.time.LocalDateTime> nextAttemptAt = createDateTime("nextAttemptAt", java.time.LocalDateTime.class);

    public final NumberPath<Long> outboxId = createNumber("outboxId", Long.class);

    public final MapPath<String, Object, SimplePath<Object>> payload = this.<String, Object, SimplePath<Object>>createMap("payload", String.class, Object.class, SimplePath.class);

    public final StringPath pgPaymentId = createString("pgPaymentId");

    public final MapPath<String, Object, SimplePath<Object>> result = this.<String, Object, SimplePath<Object>>createMap("result", String.class, Object.class, SimplePath.class);

    public final StringPath status = createString("status");

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public QBankTransferOutbox(String variable) {
        super(BankTransferOutbox.class, forVariable(variable));
    }

    public QBankTransferOutbox(Path<? extends BankTransferOutbox> path) {
        super(path.getType(), path.getMetadata());
    }

    public QBankTransferOutbox(PathMetadata metadata) {
        super(BankTransferOutbox.class, metadata);
    }

}

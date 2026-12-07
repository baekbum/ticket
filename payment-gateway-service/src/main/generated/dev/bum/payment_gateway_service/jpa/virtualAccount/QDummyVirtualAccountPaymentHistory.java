package dev.bum.payment_gateway_service.jpa.virtualAccount;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QDummyVirtualAccountPaymentHistory is a Querydsl query type for DummyVirtualAccountPaymentHistory
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QDummyVirtualAccountPaymentHistory extends EntityPathBase<DummyVirtualAccountPaymentHistory> {

    private static final long serialVersionUID = -1031495431L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QDummyVirtualAccountPaymentHistory dummyVirtualAccountPaymentHistory = new QDummyVirtualAccountPaymentHistory("dummyVirtualAccountPaymentHistory");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final NumberPath<Long> historyId = createNumber("historyId", Long.class);

    public final EnumPath<VirtualAccountPaymentHistoryType> historyType = createEnum("historyType", VirtualAccountPaymentHistoryType.class);

    public final StringPath message = createString("message");

    public final StringPath paymentNo = createString("paymentNo");

    public final QDummyVirtualAccount virtualAccount;

    public QDummyVirtualAccountPaymentHistory(String variable) {
        this(DummyVirtualAccountPaymentHistory.class, forVariable(variable), INITS);
    }

    public QDummyVirtualAccountPaymentHistory(Path<? extends DummyVirtualAccountPaymentHistory> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QDummyVirtualAccountPaymentHistory(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QDummyVirtualAccountPaymentHistory(PathMetadata metadata, PathInits inits) {
        this(DummyVirtualAccountPaymentHistory.class, metadata, inits);
    }

    public QDummyVirtualAccountPaymentHistory(Class<? extends DummyVirtualAccountPaymentHistory> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.virtualAccount = inits.isInitialized("virtualAccount") ? new QDummyVirtualAccount(forProperty("virtualAccount")) : null;
    }

}

package dev.bum.payment_gateway_service.jpa.virtualAccount;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QBankVirtualAccountCancellation is a Querydsl query type for BankVirtualAccountCancellation
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QBankVirtualAccountCancellation extends EntityPathBase<BankVirtualAccountCancellation> {

    private static final long serialVersionUID = -1779865984L;

    public static final QBankVirtualAccountCancellation bankVirtualAccountCancellation = new QBankVirtualAccountCancellation("bankVirtualAccountCancellation");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final StringPath pgPaymentId = createString("pgPaymentId");

    public final MapPath<String, Object, SimplePath<Object>> requestPayload = this.<String, Object, SimplePath<Object>>createMap("requestPayload", String.class, Object.class, SimplePath.class);

    public final MapPath<String, Object, SimplePath<Object>> resultPayload = this.<String, Object, SimplePath<Object>>createMap("resultPayload", String.class, Object.class, SimplePath.class);

    public QBankVirtualAccountCancellation(String variable) {
        super(BankVirtualAccountCancellation.class, forVariable(variable));
    }

    public QBankVirtualAccountCancellation(Path<? extends BankVirtualAccountCancellation> path) {
        super(path.getType(), path.getMetadata());
    }

    public QBankVirtualAccountCancellation(PathMetadata metadata) {
        super(BankVirtualAccountCancellation.class, metadata);
    }

}

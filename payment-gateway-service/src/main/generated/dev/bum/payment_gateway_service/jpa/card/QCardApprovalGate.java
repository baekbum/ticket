package dev.bum.payment_gateway_service.jpa.card;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QCardApprovalGate is a Querydsl query type for CardApprovalGate
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QCardApprovalGate extends EntityPathBase<CardApprovalGate> {

    private static final long serialVersionUID = -777058673L;

    public static final QCardApprovalGate cardApprovalGate = new QCardApprovalGate("cardApprovalGate");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final StringPath buyerReference = createString("buyerReference");

    public final BooleanPath closed = createBoolean("closed");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final DateTimePath<java.time.LocalDateTime> expiresAt = createDateTime("expiresAt", java.time.LocalDateTime.class);

    public final StringPath pgPaymentId = createString("pgPaymentId");

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public QCardApprovalGate(String variable) {
        super(CardApprovalGate.class, forVariable(variable));
    }

    public QCardApprovalGate(Path<? extends CardApprovalGate> path) {
        super(path.getType(), path.getMetadata());
    }

    public QCardApprovalGate(PathMetadata metadata) {
        super(CardApprovalGate.class, metadata);
    }

}

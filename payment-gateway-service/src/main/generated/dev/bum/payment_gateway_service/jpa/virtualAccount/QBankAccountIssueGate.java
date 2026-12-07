package dev.bum.payment_gateway_service.jpa.virtualAccount;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QBankAccountIssueGate is a Querydsl query type for BankAccountIssueGate
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QBankAccountIssueGate extends EntityPathBase<BankAccountIssueGate> {

    private static final long serialVersionUID = 149800722L;

    public static final QBankAccountIssueGate bankAccountIssueGate = new QBankAccountIssueGate("bankAccountIssueGate");

    public final NumberPath<java.math.BigDecimal> amount = createNumber("amount", java.math.BigDecimal.class);

    public final EnumPath<dev.bum.common.service.ticket.payment.enums.BankCompany> bankCompany = createEnum("bankCompany", dev.bum.common.service.ticket.payment.enums.BankCompany.class);

    public final BooleanPath closed = createBoolean("closed");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final DateTimePath<java.time.LocalDateTime> expiresAt = createDateTime("expiresAt", java.time.LocalDateTime.class);

    public final StringPath pgPaymentId = createString("pgPaymentId");

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public QBankAccountIssueGate(String variable) {
        super(BankAccountIssueGate.class, forVariable(variable));
    }

    public QBankAccountIssueGate(Path<? extends BankAccountIssueGate> path) {
        super(path.getType(), path.getMetadata());
    }

    public QBankAccountIssueGate(PathMetadata metadata) {
        super(BankAccountIssueGate.class, metadata);
    }

}

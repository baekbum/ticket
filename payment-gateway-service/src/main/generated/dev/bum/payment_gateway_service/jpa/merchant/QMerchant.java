package dev.bum.payment_gateway_service.jpa.merchant;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QMerchant is a Querydsl query type for Merchant
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QMerchant extends EntityPathBase<Merchant> {

    private static final long serialVersionUID = 46390081L;

    public static final QMerchant merchant = new QMerchant("merchant");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final StringPath credentialHash = createString("credentialHash");

    public final NumberPath<Long> merchantId = createNumber("merchantId", Long.class);

    public final StringPath merchantName = createString("merchantName");

    public final StringPath notificationContract = createString("notificationContract");

    public final StringPath notificationTargetKey = createString("notificationTargetKey");

    public final EnumPath<MerchantStatus> status = createEnum("status", MerchantStatus.class);

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public QMerchant(String variable) {
        super(Merchant.class, forVariable(variable));
    }

    public QMerchant(Path<? extends Merchant> path) {
        super(path.getType(), path.getMetadata());
    }

    public QMerchant(PathMetadata metadata) {
        super(Merchant.class, metadata);
    }

}

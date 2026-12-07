package dev.bum.payment_gateway_service.jpa.merchant;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QMerchantNotificationEndpoint is a Querydsl query type for MerchantNotificationEndpoint
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QMerchantNotificationEndpoint extends EntityPathBase<MerchantNotificationEndpoint> {

    private static final long serialVersionUID = 113890433L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QMerchantNotificationEndpoint merchantNotificationEndpoint = new QMerchantNotificationEndpoint("merchantNotificationEndpoint");

    public final BooleanPath active = createBoolean("active");

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final NumberPath<Long> endpointId = createNumber("endpointId", Long.class);

    public final QMerchant merchant;

    public final StringPath notificationUrl = createString("notificationUrl");

    public final StringPath serviceTokenCiphertext = createString("serviceTokenCiphertext");

    public final StringPath targetKey = createString("targetKey");

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public QMerchantNotificationEndpoint(String variable) {
        this(MerchantNotificationEndpoint.class, forVariable(variable), INITS);
    }

    public QMerchantNotificationEndpoint(Path<? extends MerchantNotificationEndpoint> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QMerchantNotificationEndpoint(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QMerchantNotificationEndpoint(PathMetadata metadata, PathInits inits) {
        this(MerchantNotificationEndpoint.class, metadata, inits);
    }

    public QMerchantNotificationEndpoint(Class<? extends MerchantNotificationEndpoint> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.merchant = inits.isInitialized("merchant") ? new QMerchant(forProperty("merchant")) : null;
    }

}

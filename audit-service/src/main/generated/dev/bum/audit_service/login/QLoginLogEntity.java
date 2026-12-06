package dev.bum.audit_service.login;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QLoginLogEntity is a Querydsl query type for LoginLogEntity
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QLoginLogEntity extends EntityPathBase<LoginLogEntity> {

    private static final long serialVersionUID = 1936631693L;

    public static final QLoginLogEntity loginLogEntity = new QLoginLogEntity("loginLogEntity");

    public final NumberPath<Long> authId = createNumber("authId", Long.class);

    public final EnumPath<LoginAuthMethod> authMethod = createEnum("authMethod", LoginAuthMethod.class);

    public final DateTimePath<java.time.LocalDateTime> createdAt = createDateTime("createdAt", java.time.LocalDateTime.class);

    public final StringPath eventId = createString("eventId");

    public final StringPath failureReason = createString("failureReason");

    public final NumberPath<Long> id = createNumber("id", Long.class);

    public final StringPath ipAddress = createString("ipAddress");

    public final StringPath loginId = createString("loginId");

    public final DateTimePath<java.time.LocalDateTime> occurredAt = createDateTime("occurredAt", java.time.LocalDateTime.class);

    public final StringPath requestId = createString("requestId");

    public final EnumPath<LoginResult> result = createEnum("result", LoginResult.class);

    public final StringPath sessionId = createString("sessionId");

    public final StringPath traceId = createString("traceId");

    public final StringPath userAgent = createString("userAgent");

    public QLoginLogEntity(String variable) {
        super(LoginLogEntity.class, forVariable(variable));
    }

    public QLoginLogEntity(Path<? extends LoginLogEntity> path) {
        super(path.getType(), path.getMetadata());
    }

    public QLoginLogEntity(PathMetadata metadata) {
        super(LoginLogEntity.class, metadata);
    }

}

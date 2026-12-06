package dev.bum.audit_service.ticketing.explanation.jpa;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QTicketingExplanationSanctionEntity is a Querydsl query type for TicketingExplanationSanctionEntity
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QTicketingExplanationSanctionEntity extends EntityPathBase<TicketingExplanationSanctionEntity> {

    private static final long serialVersionUID = -607009753L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QTicketingExplanationSanctionEntity ticketingExplanationSanctionEntity = new QTicketingExplanationSanctionEntity("ticketingExplanationSanctionEntity");

    public final DateTimePath<java.time.Instant> cancellationCompletedAt = createDateTime("cancellationCompletedAt", java.time.Instant.class);

    public final NumberPath<Long> caseId = createNumber("caseId", Long.class);

    public final QTicketingExplanationEntity explanation;

    public final StringPath lastFailure = createString("lastFailure");

    public final StringPath legacyAction = createString("legacyAction");

    public final DateTimePath<java.time.Instant> requestedAt = createDateTime("requestedAt", java.time.Instant.class);

    public final StringPath requestedBy = createString("requestedBy");

    public final NumberPath<Long> reservationId = createNumber("reservationId", Long.class);

    public final DatePath<java.time.LocalDate> suspendUntil = createDate("suspendUntil", java.time.LocalDate.class);

    public final DateTimePath<java.time.Instant> suspensionCompletedAt = createDateTime("suspensionCompletedAt", java.time.Instant.class);

    public final StringPath suspensionFailure = createString("suspensionFailure");

    public final DateTimePath<java.time.Instant> suspensionRequestedAt = createDateTime("suspensionRequestedAt", java.time.Instant.class);

    public final StringPath suspensionRequestedBy = createString("suspensionRequestedBy");

    public QTicketingExplanationSanctionEntity(String variable) {
        this(TicketingExplanationSanctionEntity.class, forVariable(variable), INITS);
    }

    public QTicketingExplanationSanctionEntity(Path<? extends TicketingExplanationSanctionEntity> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QTicketingExplanationSanctionEntity(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QTicketingExplanationSanctionEntity(PathMetadata metadata, PathInits inits) {
        this(TicketingExplanationSanctionEntity.class, metadata, inits);
    }

    public QTicketingExplanationSanctionEntity(Class<? extends TicketingExplanationSanctionEntity> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.explanation = inits.isInitialized("explanation") ? new QTicketingExplanationEntity(forProperty("explanation"), inits.get("explanation")) : null;
    }

}

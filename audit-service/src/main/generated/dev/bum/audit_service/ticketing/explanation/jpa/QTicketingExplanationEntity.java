package dev.bum.audit_service.ticketing.explanation.jpa;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QTicketingExplanationEntity is a Querydsl query type for TicketingExplanationEntity
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QTicketingExplanationEntity extends EntityPathBase<TicketingExplanationEntity> {

    private static final long serialVersionUID = -1178236880L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QTicketingExplanationEntity ticketingExplanationEntity = new QTicketingExplanationEntity("ticketingExplanationEntity");

    public final NumberPath<Long> cancellationReservationId = createNumber("cancellationReservationId", Long.class);

    public final DateTimePath<java.time.Instant> cancellationTargetSelectedAt = createDateTime("cancellationTargetSelectedAt", java.time.Instant.class);

    public final StringPath cancellationTargetSelectedBy = createString("cancellationTargetSelectedBy");

    public final NumberPath<Integer> currentRound = createNumber("currentRound", Integer.class);

    public final dev.bum.audit_service.ticketing.detection.jpa.QTicketingDetectionLogEntity detectionLog;

    public final DateTimePath<java.time.Instant> explanationRequestedAt = createDateTime("explanationRequestedAt", java.time.Instant.class);

    public final NumberPath<Long> id = createNumber("id", Long.class);

    public final DateTimePath<java.time.Instant> reviewedAt = createDateTime("reviewedAt", java.time.Instant.class);

    public final StringPath reviewedBy = createString("reviewedBy");

    public final StringPath reviewNote = createString("reviewNote");

    public final EnumPath<dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Status> status = createEnum("status", dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Status.class);

    public QTicketingExplanationEntity(String variable) {
        this(TicketingExplanationEntity.class, forVariable(variable), INITS);
    }

    public QTicketingExplanationEntity(Path<? extends TicketingExplanationEntity> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QTicketingExplanationEntity(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QTicketingExplanationEntity(PathMetadata metadata, PathInits inits) {
        this(TicketingExplanationEntity.class, metadata, inits);
    }

    public QTicketingExplanationEntity(Class<? extends TicketingExplanationEntity> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.detectionLog = inits.isInitialized("detectionLog") ? new dev.bum.audit_service.ticketing.detection.jpa.QTicketingDetectionLogEntity(forProperty("detectionLog")) : null;
    }

}

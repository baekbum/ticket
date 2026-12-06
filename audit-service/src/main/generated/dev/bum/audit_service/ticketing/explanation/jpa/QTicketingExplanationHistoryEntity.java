package dev.bum.audit_service.ticketing.explanation.jpa;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QTicketingExplanationHistoryEntity is a Querydsl query type for TicketingExplanationHistoryEntity
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QTicketingExplanationHistoryEntity extends EntityPathBase<TicketingExplanationHistoryEntity> {

    private static final long serialVersionUID = 408178858L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QTicketingExplanationHistoryEntity ticketingExplanationHistoryEntity = new QTicketingExplanationHistoryEntity("ticketingExplanationHistoryEntity");

    public final EnumPath<dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Action> action = createEnum("action", dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Action.class);

    public final StringPath actorId = createString("actorId");

    public final DateTimePath<java.time.Instant> createdAt = createDateTime("createdAt", java.time.Instant.class);

    public final dev.bum.audit_service.ticketing.detection.jpa.QTicketingDetectionLogEntity detectionLog;

    public final QTicketingExplanationEntity explanation;

    public final NumberPath<Long> id = createNumber("id", Long.class);

    public final StringPath note = createString("note");

    public final NumberPath<Integer> roundNumber = createNumber("roundNumber", Integer.class);

    public QTicketingExplanationHistoryEntity(String variable) {
        this(TicketingExplanationHistoryEntity.class, forVariable(variable), INITS);
    }

    public QTicketingExplanationHistoryEntity(Path<? extends TicketingExplanationHistoryEntity> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QTicketingExplanationHistoryEntity(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QTicketingExplanationHistoryEntity(PathMetadata metadata, PathInits inits) {
        this(TicketingExplanationHistoryEntity.class, metadata, inits);
    }

    public QTicketingExplanationHistoryEntity(Class<? extends TicketingExplanationHistoryEntity> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.detectionLog = inits.isInitialized("detectionLog") ? new dev.bum.audit_service.ticketing.detection.jpa.QTicketingDetectionLogEntity(forProperty("detectionLog")) : null;
        this.explanation = inits.isInitialized("explanation") ? new QTicketingExplanationEntity(forProperty("explanation"), inits.get("explanation")) : null;
    }

}

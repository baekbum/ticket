package dev.bum.audit_service.ticketing.explanation.jpa;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QTicketingExplanationSubmissionEntity is a Querydsl query type for TicketingExplanationSubmissionEntity
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QTicketingExplanationSubmissionEntity extends EntityPathBase<TicketingExplanationSubmissionEntity> {

    private static final long serialVersionUID = 292473436L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QTicketingExplanationSubmissionEntity ticketingExplanationSubmissionEntity = new QTicketingExplanationSubmissionEntity("ticketingExplanationSubmissionEntity");

    public final StringPath body = createString("body");

    public final QTicketingExplanationEntity explanation;

    public final NumberPath<Long> id = createNumber("id", Long.class);

    public final NumberPath<Integer> roundNumber = createNumber("roundNumber", Integer.class);

    public final DateTimePath<java.time.Instant> submittedAt = createDateTime("submittedAt", java.time.Instant.class);

    public QTicketingExplanationSubmissionEntity(String variable) {
        this(TicketingExplanationSubmissionEntity.class, forVariable(variable), INITS);
    }

    public QTicketingExplanationSubmissionEntity(Path<? extends TicketingExplanationSubmissionEntity> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QTicketingExplanationSubmissionEntity(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QTicketingExplanationSubmissionEntity(PathMetadata metadata, PathInits inits) {
        this(TicketingExplanationSubmissionEntity.class, metadata, inits);
    }

    public QTicketingExplanationSubmissionEntity(Class<? extends TicketingExplanationSubmissionEntity> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.explanation = inits.isInitialized("explanation") ? new QTicketingExplanationEntity(forProperty("explanation"), inits.get("explanation")) : null;
    }

}

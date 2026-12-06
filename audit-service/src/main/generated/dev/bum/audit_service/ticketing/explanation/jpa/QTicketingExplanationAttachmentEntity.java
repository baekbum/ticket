package dev.bum.audit_service.ticketing.explanation.jpa;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QTicketingExplanationAttachmentEntity is a Querydsl query type for TicketingExplanationAttachmentEntity
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QTicketingExplanationAttachmentEntity extends EntityPathBase<TicketingExplanationAttachmentEntity> {

    private static final long serialVersionUID = -981341453L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QTicketingExplanationAttachmentEntity ticketingExplanationAttachmentEntity = new QTicketingExplanationAttachmentEntity("ticketingExplanationAttachmentEntity");

    public final ArrayPath<byte[], Byte> content = createArray("content", byte[].class);

    public final StringPath contentType = createString("contentType");

    public final NumberPath<Long> id = createNumber("id", Long.class);

    public final StringPath originalName = createString("originalName");

    public final NumberPath<Long> sizeBytes = createNumber("sizeBytes", Long.class);

    public final StringPath storageKey = createString("storageKey");

    public final QTicketingExplanationSubmissionEntity submission;

    public QTicketingExplanationAttachmentEntity(String variable) {
        this(TicketingExplanationAttachmentEntity.class, forVariable(variable), INITS);
    }

    public QTicketingExplanationAttachmentEntity(Path<? extends TicketingExplanationAttachmentEntity> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QTicketingExplanationAttachmentEntity(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QTicketingExplanationAttachmentEntity(PathMetadata metadata, PathInits inits) {
        this(TicketingExplanationAttachmentEntity.class, metadata, inits);
    }

    public QTicketingExplanationAttachmentEntity(Class<? extends TicketingExplanationAttachmentEntity> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.submission = inits.isInitialized("submission") ? new QTicketingExplanationSubmissionEntity(forProperty("submission"), inits.get("submission")) : null;
    }

}

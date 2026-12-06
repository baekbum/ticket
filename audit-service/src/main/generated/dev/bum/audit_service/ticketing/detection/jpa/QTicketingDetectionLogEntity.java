package dev.bum.audit_service.ticketing.detection.jpa;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QTicketingDetectionLogEntity is a Querydsl query type for TicketingDetectionLogEntity
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QTicketingDetectionLogEntity extends EntityPathBase<TicketingDetectionLogEntity> {

    private static final long serialVersionUID = 926435546L;

    public static final QTicketingDetectionLogEntity ticketingDetectionLogEntity = new QTicketingDetectionLogEntity("ticketingDetectionLogEntity");

    public final DateTimePath<java.time.Instant> createdAt = createDateTime("createdAt", java.time.Instant.class);

    public final EnumPath<dev.bum.common.kafka.ticketing.TicketingDetectionType> detectionType = createEnum("detectionType", dev.bum.common.kafka.ticketing.TicketingDetectionType.class);

    public final NumberPath<Long> eventId = createNumber("eventId", Long.class);

    public final MapPath<String, Object, SimplePath<Object>> evidence = this.<String, Object, SimplePath<Object>>createMap("evidence", String.class, Object.class, SimplePath.class);

    public final NumberPath<Long> id = createNumber("id", Long.class);

    public final DateTimePath<java.time.Instant> occurredAt = createDateTime("occurredAt", java.time.Instant.class);

    public final StringPath sessionKeyHash = createString("sessionKeyHash");

    public final StringPath traceId = createString("traceId");

    public final StringPath userId = createString("userId");

    public QTicketingDetectionLogEntity(String variable) {
        super(TicketingDetectionLogEntity.class, forVariable(variable));
    }

    public QTicketingDetectionLogEntity(Path<? extends TicketingDetectionLogEntity> path) {
        super(path.getType(), path.getMetadata());
    }

    public QTicketingDetectionLogEntity(PathMetadata metadata) {
        super(TicketingDetectionLogEntity.class, metadata);
    }

}

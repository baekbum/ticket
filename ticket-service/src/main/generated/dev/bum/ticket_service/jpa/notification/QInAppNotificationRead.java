package dev.bum.ticket_service.jpa.notification;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.PathInits;


/**
 * QInAppNotificationRead is a Querydsl query type for InAppNotificationRead
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QInAppNotificationRead extends EntityPathBase<InAppNotificationRead> {

    private static final long serialVersionUID = 2023892972L;

    private static final PathInits INITS = PathInits.DIRECT2;

    public static final QInAppNotificationRead inAppNotificationRead = new QInAppNotificationRead("inAppNotificationRead");

    public final QInAppNotification notification;

    public final NumberPath<Long> notificationReadId = createNumber("notificationReadId", Long.class);

    public final DateTimePath<java.time.Instant> readAt = createDateTime("readAt", java.time.Instant.class);

    public final StringPath userId = createString("userId");

    public QInAppNotificationRead(String variable) {
        this(InAppNotificationRead.class, forVariable(variable), INITS);
    }

    public QInAppNotificationRead(Path<? extends InAppNotificationRead> path) {
        this(path.getType(), path.getMetadata(), PathInits.getFor(path.getMetadata(), INITS));
    }

    public QInAppNotificationRead(PathMetadata metadata) {
        this(metadata, PathInits.getFor(metadata, INITS));
    }

    public QInAppNotificationRead(PathMetadata metadata, PathInits inits) {
        this(InAppNotificationRead.class, metadata, inits);
    }

    public QInAppNotificationRead(Class<? extends InAppNotificationRead> type, PathMetadata metadata, PathInits inits) {
        super(type, metadata, inits);
        this.notification = inits.isInitialized("notification") ? new QInAppNotification(forProperty("notification")) : null;
    }

}


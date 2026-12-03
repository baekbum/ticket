package dev.bum.ticket_service.jpa.notification;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QInAppNotification is a Querydsl query type for InAppNotification
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QInAppNotification extends EntityPathBase<InAppNotification> {

    private static final long serialVersionUID = 2021451062L;

    public static final QInAppNotification inAppNotification = new QInAppNotification("inAppNotification");

    public final NumberPath<Long> explanationId = createNumber("explanationId", Long.class);

    public final StringPath messagePreview = createString("messagePreview");

    public final NumberPath<Long> notificationId = createNumber("notificationId", Long.class);

    public final DateTimePath<java.time.Instant> readAt = createDateTime("readAt", java.time.Instant.class);

    public final StringPath recipientUserId = createString("recipientUserId");

    public final DateTimePath<java.time.Instant> requestedAt = createDateTime("requestedAt", java.time.Instant.class);

    public final NumberPath<Integer> requestRound = createNumber("requestRound", Integer.class);

    public final StringPath sourceKey = createString("sourceKey");

    public final StringPath title = createString("title");

    public final EnumPath<dev.bum.common.service.ticket.notification.InAppNotificationType> type = createEnum("type", dev.bum.common.service.ticket.notification.InAppNotificationType.class);

    public QInAppNotification(String variable) {
        super(InAppNotification.class, forVariable(variable));
    }

    public QInAppNotification(Path<? extends InAppNotification> path) {
        super(path.getType(), path.getMetadata());
    }

    public QInAppNotification(PathMetadata metadata) {
        super(InAppNotification.class, metadata);
    }

}


package dev.bum.admin_service.kafka.dlq.history;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QDlqMessageHandleHistory is a Querydsl query type for DlqMessageHandleHistory
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QDlqMessageHandleHistory extends EntityPathBase<DlqMessageHandleHistory> {

    private static final long serialVersionUID = -1953378031L;

    public static final QDlqMessageHandleHistory dlqMessageHandleHistory = new QDlqMessageHandleHistory("dlqMessageHandleHistory");

    public final EnumPath<DlqMessageHandleAction> action = createEnum("action", DlqMessageHandleAction.class);

    public final StringPath dltTopic = createString("dltTopic");

    public final StringPath errorMessage = createString("errorMessage");

    public final DateTimePath<java.time.LocalDateTime> handledAt = createDateTime("handledAt", java.time.LocalDateTime.class);

    public final NumberPath<Long> id = createNumber("id", Long.class);

    public final StringPath messageKey = createString("messageKey");

    public final NumberPath<Long> messageOffset = createNumber("messageOffset", Long.class);

    public final StringPath modifiedPayload = createString("modifiedPayload");

    public final StringPath operator = createString("operator");

    public final StringPath originalPayload = createString("originalPayload");

    public final NumberPath<Integer> partitionNo = createNumber("partitionNo", Integer.class);

    public final BooleanPath payloadModified = createBoolean("payloadModified");

    public final StringPath reason = createString("reason");

    public final EnumPath<DlqMessageHandleStatus> status = createEnum("status", DlqMessageHandleStatus.class);

    public final StringPath targetTopic = createString("targetTopic");

    public QDlqMessageHandleHistory(String variable) {
        super(DlqMessageHandleHistory.class, forVariable(variable));
    }

    public QDlqMessageHandleHistory(Path<? extends DlqMessageHandleHistory> path) {
        super(path.getType(), path.getMetadata());
    }

    public QDlqMessageHandleHistory(PathMetadata metadata) {
        super(DlqMessageHandleHistory.class, metadata);
    }

}

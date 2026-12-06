package dev.bum.admin_service.kafka.dlq.message;

import static com.querydsl.core.types.PathMetadataFactory.*;

import com.querydsl.core.types.dsl.*;

import com.querydsl.core.types.PathMetadata;
import javax.annotation.processing.Generated;
import com.querydsl.core.types.Path;


/**
 * QDlqMessage is a Querydsl query type for DlqMessage
 */
@Generated("com.querydsl.codegen.DefaultEntitySerializer")
public class QDlqMessage extends EntityPathBase<DlqMessage> {

    private static final long serialVersionUID = -1921970520L;

    public static final QDlqMessage dlqMessage = new QDlqMessage("dlqMessage");

    public final NumberPath<Long> currentHistoryId = createNumber("currentHistoryId", Long.class);

    public final StringPath dltTopic = createString("dltTopic");

    public final StringPath headersJson = createString("headersJson");

    public final NumberPath<Long> id = createNumber("id", Long.class);

    public final ArrayPath<byte[], Byte> messageKey = createArray("messageKey", byte[].class);

    public final NumberPath<Long> messageOffset = createNumber("messageOffset", Long.class);

    public final NumberPath<Integer> partitionNo = createNumber("partitionNo", Integer.class);

    public final ArrayPath<byte[], Byte> payload = createArray("payload", byte[].class);

    public final NumberPath<Long> recordTimestamp = createNumber("recordTimestamp", Long.class);

    public final EnumPath<DlqMessageStatus> status = createEnum("status", DlqMessageStatus.class);

    public final DateTimePath<java.time.LocalDateTime> updatedAt = createDateTime("updatedAt", java.time.LocalDateTime.class);

    public QDlqMessage(String variable) {
        super(DlqMessage.class, forVariable(variable));
    }

    public QDlqMessage(Path<? extends DlqMessage> path) {
        super(path.getType(), path.getMetadata());
    }

    public QDlqMessage(PathMetadata metadata) {
        super(DlqMessage.class, metadata);
    }

}

package dev.bum.common.notification.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.bum.common.kafka.event.InAppNotificationEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** 발행 대기 중인 알림 이벤트를 Kafka로 보낸다. */
@Slf4j
public class NotificationOutboxPublisher {

    private final NotificationOutboxRepository outbox;
    private final ObjectMapper mapper;
    private final KafkaTemplate<Object, Object> kafka;
    private final String topic;

    public NotificationOutboxPublisher(
            NotificationOutboxRepository outbox,
            ObjectMapper mapper,
            KafkaTemplate<Object, Object> kafka,
            @Value("${topic.in-app-notification.name:in-app-notification}") String topic
    ) {
        this.outbox = outbox;
        this.mapper = mapper;
        this.kafka = kafka;
        this.topic = topic;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void publish(Long outboxId) {
        NotificationOutbox row = outbox.findByIdForUpdate(outboxId).orElse(null);
        if (row == null || row.getNextAttemptAt().isAfter(Instant.now())) {
            return;
        }

        try {
            InAppNotificationEvent event = mapper.readValue(row.getPayload(), InAppNotificationEvent.class);
            kafka.send(topic, event.type() + ":" + event.sourceId(), event).get(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            row.retryAt(Instant.now().plusSeconds(30));
            return;
        } catch (JsonProcessingException | RuntimeException | ExecutionException | TimeoutException ex) {
            log.warn("알림 이벤트 발행 실패. outboxId={}, reason={}", row.getOutboxId(), ex.getClass().getSimpleName());
            row.retryAt(Instant.now().plusSeconds(30));
            return;
        }
        outbox.delete(row);
    }
}

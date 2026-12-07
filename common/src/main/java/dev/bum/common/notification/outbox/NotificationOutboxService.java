package dev.bum.common.notification.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.bum.common.kafka.event.InAppNotificationEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public class NotificationOutboxService {

    private final NotificationOutboxRepository outbox;
    private final ObjectMapper mapper;
    private final String producer;

    public NotificationOutboxService(
            NotificationOutboxRepository outbox,
            ObjectMapper mapper,
            @Value("${spring.application.name}") String producer
    ) {
        this.outbox = outbox;
        this.mapper = mapper;
        this.producer = producer;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(InAppNotificationEvent event) {
        try {
            outbox.save(NotificationOutbox.builder()
                    .producer(producer)
                    .payload(mapper.writeValueAsString(event))
                    .nextAttemptAt(Instant.now())
                    .build());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("알림 이벤트를 저장할 수 없습니다.", ex);
        }
    }
}

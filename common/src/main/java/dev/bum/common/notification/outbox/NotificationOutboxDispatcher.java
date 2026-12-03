package dev.bum.common.notification.outbox;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;

@Slf4j
public class NotificationOutboxDispatcher {

    private final NotificationOutboxRepository outbox;
    private final NotificationOutboxPublisher publisher;
    private final String producer;

    public NotificationOutboxDispatcher(
            NotificationOutboxRepository outbox,
            NotificationOutboxPublisher publisher,
            @Value("${spring.application.name}") String producer
    ) {
        this.outbox = outbox;
        this.publisher = publisher;
        this.producer = producer;
    }

    @Scheduled(fixedDelayString = "${app.notification.outbox-delay-ms:5000}")
    public void publishPending() {
        outbox.findReadyIds(producer, Instant.now(), PageRequest.of(0, 50))
                .forEach(this::publishSafely);
    }

    private void publishSafely(Long outboxId) {
        if (Thread.currentThread().isInterrupted()) {
            return;
        }

        try {
            publisher.publish(outboxId);
        } catch (RuntimeException ex) {
            log.warn("알림 Outbox 처리 실패. outboxId={}, reason={}", outboxId, ex.getClass().getSimpleName());
        }
    }
}

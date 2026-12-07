package dev.bum.ticket_service.service.notification;

import dev.bum.common.kafka.event.InAppNotificationEvent;
import dev.bum.common.service.ticket.notification.InAppNotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class InAppNotificationConsumer {

    private final InAppNotificationService notifications;

    @KafkaListener(
            topics = "${topic.in-app-notification.name:in-app-notification}",
            groupId = "${spring.kafka.consumer.group-id:ticket-service-group}-notification",
            containerFactory = "notificationKafkaListenerContainerFactory",
            autoStartup = "${spring.kafka.listener.auto-startup:true}"
    )
    public void receive(InAppNotificationEvent event) {
        switch (event.type()) {
            case EXPLANATION_REQUESTED, REEXPLANATION_REQUESTED -> notifications.explanationRequested(
                    event.recipientUserId(), event.sourceId(), event.requestRound(),
                    event.type() == InAppNotificationType.REEXPLANATION_REQUESTED,
                    event.requestedAt());
            case NOTICE -> notifications.noticePublished(event.sourceId(), event.noticeTitle(), event.requestedAt());
            default -> throw new IllegalArgumentException("지원하지 않는 외부 알림 유형입니다.");
        }
    }
}

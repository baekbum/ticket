package dev.bum.support_service.config;

import dev.bum.common.notification.outbox.NotificationOutboxDispatcher;
import dev.bum.common.notification.outbox.NotificationOutboxPublisher;
import dev.bum.common.notification.outbox.NotificationOutboxService;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Import({NotificationOutboxService.class, NotificationOutboxDispatcher.class, NotificationOutboxPublisher.class})
public class NotificationOutboxConfig {
}

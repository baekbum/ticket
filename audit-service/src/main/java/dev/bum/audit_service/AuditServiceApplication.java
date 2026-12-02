package dev.bum.audit_service;

import dev.bum.common.notification.outbox.NotificationOutbox;
import dev.bum.common.notification.outbox.NotificationOutboxDispatcher;
import dev.bum.common.notification.outbox.NotificationOutboxPublisher;
import dev.bum.common.notification.outbox.NotificationOutboxService;
import dev.bum.common.notification.outbox.NotificationOutboxRepository;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableFeignClients
@EnableScheduling
@EntityScan(basePackageClasses = {AuditServiceApplication.class, NotificationOutbox.class})
@EnableJpaRepositories(basePackageClasses = {AuditServiceApplication.class, NotificationOutboxRepository.class})
@Import({NotificationOutboxService.class, NotificationOutboxDispatcher.class, NotificationOutboxPublisher.class})
@SpringBootApplication(scanBasePackages = {"dev.bum.audit_service", "dev.bum.common"})
public class AuditServiceApplication {

    public static void main(String[] args) {

	    SpringApplication.run(AuditServiceApplication.class, args);
	}
}

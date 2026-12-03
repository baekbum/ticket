package dev.bum.support_service;

import dev.bum.common.notification.outbox.NotificationOutbox;
import dev.bum.common.notification.outbox.NotificationOutboxRepository;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@EntityScan(basePackageClasses = {SupportServiceApplication.class, NotificationOutbox.class})
@EnableJpaRepositories(basePackageClasses = {SupportServiceApplication.class, NotificationOutboxRepository.class})
@SpringBootApplication(scanBasePackages = {"dev.bum.support_service", "dev.bum.common"})
public class SupportServiceApplication {

    public static void main(String[] args) {

	    SpringApplication.run(SupportServiceApplication.class, args);
	}
}

package dev.bum.audit_service.ticketing;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.bum.audit_service.ticketing.explanation.client.ExplanationStorageClient;
import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogEntity;
import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogJpaRepository;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationHistoryJpaRepository;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationRepository;
import dev.bum.audit_service.ticketing.explanation.repository.TicketingExplanationDetailsRepository;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationService;
import dev.bum.common.kafka.event.InAppNotificationEvent;
import dev.bum.common.kafka.ticketing.TicketingDetectionType;
import dev.bum.common.notification.outbox.NotificationOutbox;
import dev.bum.common.notification.outbox.NotificationOutboxRepository;
import dev.bum.common.notification.outbox.NotificationOutboxService;
import dev.bum.common.service.ticket.notification.InAppNotificationType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest(properties = {
        "spring.application.name=audit-service",
        "spring.datasource.url=jdbc:h2:mem:audit_notification;MODE=PostgreSQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = TicketingExplanationNotificationTransactionTest.Config.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TicketingExplanationNotificationTransactionTest {

    @Configuration(proxyBeanMethods = false)
    @EntityScan(basePackageClasses = {
            TicketingDetectionLogEntity.class, TicketingExplanationEntity.class, NotificationOutbox.class
    })
    @EnableJpaRepositories(basePackageClasses = {
            TicketingDetectionLogJpaRepository.class, TicketingExplanationRepository.class, NotificationOutboxRepository.class
    })
    @Import({TicketingExplanationService.class, TicketingExplanationDetailsRepository.class,
            ExplanationStorageClient.class, NotificationOutboxService.class})
    static class Config {

        @Bean
        ObjectMapper objectMapper() {
            return Jackson2ObjectMapperBuilder.json().build();
        }
    }

    @Autowired TicketingDetectionLogJpaRepository detections;
    @Autowired TicketingExplanationRepository explanations;
    @Autowired TicketingExplanationHistoryJpaRepository history;
    @Autowired NotificationOutboxRepository outbox;
    @Autowired TicketingExplanationService service;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired ObjectMapper mapper;

    @Test
    void failedWriteAndLateRollbackLeaveNoOutboxAndRetryCreatesOneEvent() throws Exception {
        long logId = detections.save(TicketingDetectionLogEntity.builder()
                .eventId(3L)
                .userId("iu")
                .sessionKeyHash("a".repeat(64))
                .detectionType(TicketingDetectionType.PREPARE_TOO_FAST)
                .build()).getId();

        assertThatThrownBy(() -> service.openFromDetection(logId, "x".repeat(51), null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(explanations.count()).isZero();
        assertThat(history.count()).isZero();
        assertThat(outbox.count()).isZero();

        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            service.openFromDetection(logId, "admin", null);
            assertThat(outbox.count()).isEqualTo(1L);
            status.setRollbackOnly();
        });
        assertThat(explanations.count()).isZero();
        assertThat(history.count()).isZero();
        assertThat(outbox.count()).isZero();

        long explanationId = service.openFromDetection(logId, "admin", null).id();
        assertThat(service.openFromDetection(logId, "admin", null).id()).isEqualTo(explanationId);
        assertThat(service.list(3L, " iu ", null, 0, 1).getContent())
                .singleElement().satisfies(item -> assertThat(item.id()).isEqualTo(explanationId));
        assertThat(service.listMine("iu", 1, 1).getPage().getTotalElements()).isEqualTo(1);
        assertThat(service.listMine("other", 0, 1).getContent()).isEmpty();
        assertThat(history.count()).isEqualTo(1L);
        assertThat(outbox.findAll()).hasSize(1);
        InAppNotificationEvent event = mapper.readValue(outbox.findAll().getFirst().getPayload(), InAppNotificationEvent.class);
        assertThat(event.type()).isEqualTo(InAppNotificationType.EXPLANATION_REQUESTED);
        assertThat(event.recipientUserId()).isEqualTo("iu");
        assertThat(event.sourceId()).isEqualTo(explanationId);
        assertThat(event.requestRound()).isEqualTo(1);
    }
}

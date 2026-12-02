package dev.bum.ticket_service.service.notification;

import dev.bum.common.service.ticket.notification.InAppNotificationType;
import dev.bum.ticket_service.jpa.notification.InAppNotification;
import dev.bum.ticket_service.jpa.notification.InAppNotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:notification_test;MODE=PostgreSQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = InAppNotificationIntegrationTest.Config.class)
class InAppNotificationIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-01T15:00:00Z");
    private static final LocalDateTime DEADLINE = LocalDateTime.of(2026, 12, 9, 18, 0);

    @Configuration(proxyBeanMethods = false)
    @EntityScan(basePackageClasses = InAppNotification.class)
    @EnableJpaRepositories(basePackageClasses = InAppNotificationRepository.class)
    @Import(InAppNotificationService.class)
    static class Config {
    }

    @Autowired InAppNotificationService notifications;
    @Autowired InAppNotificationRepository repository;

    @Test
    void storesOneBroadcastAndOnePrivateNotificationPerExplanationRound() {
        notifications.noticePublished(1L, "공지 제목", NOW);
        notifications.noticePublished(1L, "공지 제목", NOW);
        notifications.explanationRequested("user-1", 1L, 1, false, NOW);
        notifications.explanationRequested("user-1", 1L, 1, false, NOW);
        notifications.explanationRequested("user-1", 1L, 2, true, NOW);

        assertThat(repository.findAll()).hasSize(3)
                .anySatisfy(notice -> {
                    assertThat(notice.getType()).isEqualTo(InAppNotificationType.NOTICE);
                    assertThat(notice.getRecipientUserId()).isNull();
                })
                .anySatisfy(request -> {
                    assertThat(request.getType()).isEqualTo(InAppNotificationType.EXPLANATION_REQUESTED);
                    assertThat(request.getRecipientUserId()).isEqualTo("user-1");
                    assertThat(request.getMessagePreview()).isEqualTo("마이티켓에서 소명 요청 내용을 확인해 주세요.");
                    assertThat(request.getReadAt()).isNull();
                })
                .anySatisfy(request -> {
                    assertThat(request.getType()).isEqualTo(InAppNotificationType.REEXPLANATION_REQUESTED);
                    assertThat(request.getRequestRound()).isEqualTo(2);
                });
    }

    @Test
    void storesSevenDayAndSameDayRemindersSeparately() {
        notifications.couponReminder("user-1", 1L, DEADLINE, 7, NOW);
        notifications.couponReminder("user-1", 1L, DEADLINE, 7, NOW);
        notifications.couponReminder("user-1", 1L, DEADLINE, 0, NOW);
        notifications.depositReminder("user-1", 1L, "서울 콘서트", DEADLINE, NOW);

        assertThat(repository.findAll()).extracting(InAppNotification::getMessagePreview)
                .containsExactlyInAnyOrder("쿠폰 유효기간이 7일 남았습니다.", "쿠폰이 오늘 만료 예정입니다.",
                        "「서울 콘서트」 예매의 입금 기한이 오늘까지입니다.");
    }
}

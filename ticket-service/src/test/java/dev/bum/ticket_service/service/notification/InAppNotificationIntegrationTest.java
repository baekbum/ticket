package dev.bum.ticket_service.service.notification;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.ticket.notification.InAppNotificationType;
import dev.bum.ticket_service.dto.notification.InAppNotificationResponse;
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
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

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
    @Import({InAppNotificationService.class, MyNotificationService.class})
    static class Config {
    }

    @Autowired InAppNotificationService notifications;
    @Autowired InAppNotificationRepository repository;
    @Autowired MyNotificationService myNotifications;
    @MockitoBean Clock clock;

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

    @Test
    void listsOnlyPersonalAndBroadcastNotificationsInStableNewestOrder() {
        notifications.noticePublished(1L, "공지", NOW.minusSeconds(60));
        notifications.explanationRequested("user-1", 1L, 1, false, NOW);
        notifications.explanationRequested("user-2", 2L, 1, false, NOW.plusSeconds(60));
        notifications.reservationCompleted("user-1", 3L, "공연", NOW);

        CustomPageResponse<InAppNotificationResponse> firstPage = myNotifications.list("user-1", 0, 2);
        assertThat(firstPage.getContent()).extracting(InAppNotificationResponse::type)
                .containsExactly(InAppNotificationType.RESERVATION_COMPLETED, InAppNotificationType.EXPLANATION_REQUESTED);
        assertThat(firstPage.getPage().getTotalElements()).isEqualTo(3L);
        assertThat(myNotifications.list("user-1", 1, 2).getContent()).extracting(InAppNotificationResponse::type)
                .containsExactly(InAppNotificationType.NOTICE);
        assertThatThrownBy(() -> myNotifications.list("user-1", 0, 101))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void readsAreIdempotentAndBroadcastReadStateIsPrivateToEachUser() {
        notifications.noticePublished(1L, "공지", NOW);
        notifications.explanationRequested("user-1", 1L, 1, false, NOW.plusSeconds(60));

        long privateId = myNotifications.list("user-1", 0, 20).getContent().getFirst().notificationId();
        long noticeId = myNotifications.list("user-2", 0, 20).getContent().getFirst().notificationId();
        assertThat(myNotifications.unreadStatus("user-1").hasUnread()).isTrue();
        assertThat(myNotifications.unreadStatus("user-2").hasUnread()).isTrue();
        assertThatThrownBy(() -> myNotifications.markRead("user-2", privateId))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        Instant firstReadAt = NOW.plusSeconds(120);
        when(clock.instant()).thenReturn(firstReadAt);
        myNotifications.markRead("user-1", privateId);
        assertThat(myNotifications.unreadStatus("user-1").hasUnread()).isTrue();
        myNotifications.markRead("user-1", noticeId);
        when(clock.instant()).thenReturn(firstReadAt.plusSeconds(60));
        myNotifications.markRead("user-1", privateId);
        myNotifications.markRead("user-1", noticeId);

        assertThat(myNotifications.unreadStatus("user-1").hasUnread()).isFalse();
        assertThat(myNotifications.list("user-1", 0, 20).getContent()).extracting(InAppNotificationResponse::readAt)
                .containsExactly(firstReadAt, firstReadAt);
        assertThat(myNotifications.unreadStatus("user-2").hasUnread()).isTrue();
        assertThat(myNotifications.list("user-2", 0, 20).getContent().getFirst().readAt()).isNull();
        assertThat(repository.findById(noticeId).orElseThrow().getReadAt()).isNull();

        myNotifications.markRead("user-2", noticeId);
        assertThat(myNotifications.unreadStatus("user-2").hasUnread()).isFalse();
    }
}

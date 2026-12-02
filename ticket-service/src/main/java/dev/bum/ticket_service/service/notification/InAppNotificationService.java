package dev.bum.ticket_service.service.notification;

import dev.bum.ticket_service.jpa.notification.InAppNotification;
import dev.bum.ticket_service.jpa.notification.InAppNotificationRepository;
import dev.bum.common.service.ticket.notification.InAppNotificationType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;

import static dev.bum.common.service.ticket.notification.InAppNotificationType.*;

@Service
@RequiredArgsConstructor
@Transactional
public class InAppNotificationService {

    private final InAppNotificationRepository notifications;

    public void explanationRequested(String userId, long explanationId, int round, boolean requestedAgain, Instant requestedAt) {
        InAppNotificationType type = requestedAgain ? REEXPLANATION_REQUESTED : EXPLANATION_REQUESTED;
        String title = requestedAgain ? "재소명 요청" : "소명 요청";
        String preview = requestedAgain ? "마이티켓에서 재소명 요청 내용을 확인해 주세요."
                : "마이티켓에서 소명 요청 내용을 확인해 주세요.";
        notifications.insertOnce(InAppNotification.builder()
                .recipientUserId(userId)
                .explanationId(explanationId)
                .requestRound(round)
                .type(type)
                .title(title)
                .messagePreview(preview)
                .requestedAt(requestedAt)
                .sourceKey(type + ":" + explanationId + ":" + round)
                .build());
    }

    public void noticePublished(long noticeId, String noticeTitle, Instant requestedAt) {
        create(null, NOTICE, Long.toString(noticeId), "공지", noticeTitle, requestedAt);
    }

    public void reservationCompleted(String userId, long reservationId, String eventTitle, Instant requestedAt) {
        create(userId, RESERVATION_COMPLETED, Long.toString(reservationId), "예매 완료",
                eventName(eventTitle) + " 예매가 완료되었습니다.", requestedAt);
    }

    public void couponReminder(String userId, long couponId, LocalDateTime deadline, int days, Instant requestedAt) {
        String preview = days == 0 ? "쿠폰이 오늘 만료 예정입니다." : "쿠폰 유효기간이 " + days + "일 남았습니다.";
        create(userId, COUPON_EXPIRY_REMINDER, couponId + ":" + deadline + ":" + days,
                "쿠폰 만료 예정", preview, requestedAt);
    }

    public void couponExpired(String userId, long couponId, LocalDateTime deadline, Instant requestedAt) {
        create(userId, COUPON_EXPIRED, couponId + ":" + deadline, "쿠폰 만료",
                "쿠폰 유효기간이 만료되었습니다.", requestedAt);
    }

    public void depositReminder(String userId, long paymentId, String eventTitle, LocalDateTime deadline, Instant requestedAt) {
        create(userId, DEPOSIT_EXPIRY_REMINDER, paymentId + ":" + deadline, "입금 기한 안내",
                eventName(eventTitle) + " 예매의 입금 기한이 오늘까지입니다.", requestedAt);
    }

    public void depositExpired(String userId, long paymentId, String eventTitle, Instant requestedAt) {
        create(userId, DEPOSIT_EXPIRED, Long.toString(paymentId), "입금 기한 만료",
                eventName(eventTitle) + " 예매의 입금 기한이 지났습니다.", requestedAt);
    }

    private void create(String userId, InAppNotificationType type, String key, String title, String preview, Instant requestedAt) {
        notifications.insertOnce(InAppNotification.builder()
                .recipientUserId(userId)
                .type(type)
                .title(title)
                .messagePreview(preview)
                .requestedAt(requestedAt)
                .sourceKey(type + ":" + (userId == null ? "" : userId.length() + ":" + userId + ":") + key)
                .build());
    }

    private String eventName(String title) {
        return title == null || title.isBlank() ? "공연" : "「" + title + "」";
    }
}

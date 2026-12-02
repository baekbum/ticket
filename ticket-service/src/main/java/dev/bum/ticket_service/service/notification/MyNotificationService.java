package dev.bum.ticket_service.service.notification;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.ticket_service.dto.notification.InAppNotificationResponse;
import dev.bum.ticket_service.dto.notification.UnreadNotificationResponse;
import dev.bum.ticket_service.jpa.notification.InAppNotification;
import dev.bum.ticket_service.jpa.notification.InAppNotificationRead;
import dev.bum.ticket_service.jpa.notification.InAppNotificationReadRepository;
import dev.bum.ticket_service.jpa.notification.InAppNotificationRepository;
import dev.bum.ticket_service.jpa.notification.InAppNotificationRepository.VisibleNotification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MyNotificationService {

    private final InAppNotificationRepository notifications;
    private final InAppNotificationReadRepository notificationReads;
    private final Clock clock;

    public CustomPageResponse<InAppNotificationResponse> list(String userId, int page, int size) {
        requireUser(userId);
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "조회 페이지 또는 크기가 올바르지 않습니다.");
        }

        Page<InAppNotificationResponse> results = notifications.findVisible(userId, PageRequest.of(page, size))
                .map(this::toResponse);
        return CustomPageResponse.of(results.getContent(), results.getSize(), results.getNumber(),
                results.getTotalElements(), results.getTotalPages());
    }

    public UnreadNotificationResponse unreadStatus(String userId) {
        requireUser(userId);
        boolean hasUnread = !notifications.findUnreadIds(userId, PageRequest.of(0, 1)).isEmpty();
        return UnreadNotificationResponse.builder().hasUnread(hasUnread).build();
    }

    @Transactional
    public void markRead(String userId, long notificationId) {
        requireUser(userId);
        InAppNotification notification = notifications.findVisibleByIdForUpdate(userId, notificationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "알림을 찾을 수 없습니다."));

        if (notification.getRecipientUserId() != null) {
            notification.markRead(clock.instant());
        } else if (!notificationReads.existsByNotificationAndUserId(notification, userId)) {
            notificationReads.save(InAppNotificationRead.builder()
                    .notification(notification)
                    .userId(userId)
                    .readAt(clock.instant())
                    .build());
        }
    }

    private InAppNotificationResponse toResponse(VisibleNotification notification) {
        return InAppNotificationResponse.builder()
                .notificationId(notification.getNotificationId())
                .type(notification.getType())
                .explanationId(notification.getExplanationId())
                .requestRound(notification.getRequestRound())
                .title(notification.getTitle())
                .messagePreview(notification.getMessagePreview())
                .requestedAt(notification.getRequestedAt())
                .readAt(notification.getReadAt())
                .build();
    }

    private void requireUser(String userId) {
        if (!StringUtils.hasText(userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");
        }
    }
}

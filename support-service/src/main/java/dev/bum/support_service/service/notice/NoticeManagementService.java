package dev.bum.support_service.service.notice;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.kafka.event.InAppNotificationEvent;
import dev.bum.common.notification.outbox.NotificationOutboxService;
import dev.bum.common.service.ticket.notification.InAppNotificationType;
import dev.bum.common.service.support.notice.dto.CreateNoticeRequest;
import dev.bum.common.service.support.notice.dto.NoticeResponse;
import dev.bum.common.service.support.notice.dto.NoticeSearchRequest;
import dev.bum.common.service.support.notice.dto.UpdateNoticeRequest;
import dev.bum.common.service.support.notice.enums.PublicationStatus;
import dev.bum.support_service.jpa.notice.Notice;
import dev.bum.support_service.jpa.notice.NoticeRepository;
import dev.bum.support_service.mapper.NoticeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Transactional
public class NoticeManagementService {

    // 공지사항 데이터를 조회하고 저장하는 레포지토리.
    private final NoticeRepository noticeRepository;
    private final NotificationOutboxService notificationOutbox;

    /**
     * 공지사항을 생성하고 저장한다.
     */
    public NoticeResponse insert(CreateNoticeRequest request, String authorId) {

        if (!StringUtils.hasText(authorId)) {
            throw new IllegalArgumentException("공지 작성자 정보가 필요합니다.");
        }

        Notice notice = Notice.create(
                request.title().trim(),
                request.content().trim(),
                request.category(),
                authorId.trim()
        );
        notice.changePinned(request.pinned());
        notice.changeNotifyUsers(request.notifyUsers());
        if (request.published()) {
            notice.publish();
        }

        Notice saved = noticeRepository.save(notice);
        if (request.published() && saved.isNotifyUsers()) {
            enqueuePublishedNotice(saved);
        }
        return NoticeMapper.toResponse(saved);
    }

    /**
     * 공지사항 정보를 식별자로 조회한다.
     */
    @Transactional(readOnly = true)
    public NoticeResponse selectById(Long noticeId) {

        return NoticeMapper.toResponse(findById(noticeId));
    }

    /**
     * 공지사항 정보를 조회한다.
     */
    @Transactional(readOnly = true)
    public CustomPageResponse<NoticeResponse> select(NoticeSearchRequest request) {

        Page<NoticeResponse> result = noticeRepository.findForManagement(
                        request,
                        PageRequest.of(request.getPage(), request.getSize())
                )
                .map(NoticeMapper::toResponse);

        return CustomPageResponse.of(
                result.getContent(),
                result.getSize(),
                result.getNumber(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    /**
     * 공지사항을 수정한다.
     */
    public NoticeResponse update(Long noticeId, UpdateNoticeRequest request) {

        Notice notice = findById(noticeId);
        notice.update(request.title().trim(), request.content().trim(), request.category());
        notice.changePinned(request.pinned());
        if (request.notifyUsers() != null) {
            notice.changeNotifyUsers(request.notifyUsers());
        }
        changeStatus(notice, request.status());
        return NoticeMapper.toResponse(notice);
    }

    /**
     * 공지사항을 삭제한다.
     */
    public void delete(Long noticeId) {

        Notice notice = findById(noticeId);
        notice.archive();
    }

    /**
     * 공지사항 정보를 식별자로 조회한다.
     */
    private Notice findById(Long noticeId) {

        return noticeRepository.findById(noticeId);
    }

    /**
     * 처리 상태를 변경한다.
     */
    private void changeStatus(Notice notice, PublicationStatus requestedStatus) {

        if (notice.getStatus() == requestedStatus) {
            return;
        }

        switch (requestedStatus) {
            case DRAFT -> notice.draft();
            case PUBLISHED -> {
                boolean firstPublication = notice.getPublishedAt() == null;
                notice.publish();
                if (firstPublication && notice.isNotifyUsers()) {
                    enqueuePublishedNotice(notice);
                }
            }
            case HIDDEN -> notice.hide();
            case ARCHIVED -> notice.archive();
        }
    }

    private void enqueuePublishedNotice(Notice notice) {
        notificationOutbox.enqueue(InAppNotificationEvent.builder()
                .type(InAppNotificationType.NOTICE)
                .sourceId(notice.getId())
                .noticeTitle(notice.getTitle())
                .requestedAt(Instant.now())
                .build());
    }
}

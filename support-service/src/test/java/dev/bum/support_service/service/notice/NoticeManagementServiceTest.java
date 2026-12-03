package dev.bum.support_service.service.notice;

import dev.bum.common.kafka.event.InAppNotificationEvent;
import dev.bum.common.notification.outbox.NotificationOutboxService;
import dev.bum.common.service.ticket.notification.InAppNotificationType;
import dev.bum.common.service.support.notice.dto.CreateNoticeRequest;
import dev.bum.common.service.support.notice.dto.NoticeResponse;
import dev.bum.common.service.support.notice.dto.UpdateNoticeRequest;
import dev.bum.common.service.support.notice.enums.NoticeCategory;
import dev.bum.common.service.support.notice.enums.PublicationStatus;
import dev.bum.support_service.jpa.notice.Notice;
import dev.bum.support_service.jpa.notice.NoticeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class NoticeManagementServiceTest {

    @Mock
    private NoticeRepository noticeRepository;

    @Mock
    private NotificationOutboxService notificationOutbox;

    private NoticeManagementService noticeManagementService;

    @BeforeEach
    void setUp() {
        noticeManagementService = new NoticeManagementService(noticeRepository, notificationOutbox);
    }

    @Test
    void 공개_공지사항을_생성한다() {
        CreateNoticeRequest request = CreateNoticeRequest.builder()
                .title("  서비스 점검 안내  ")
                .content("  점검 시간은 자정입니다.  ")
                .category(NoticeCategory.MAINTENANCE)
                .pinned(true)
                .published(true)
                .notifyUsers(true)
                .build();
        when(noticeRepository.save(any(Notice.class)))
                .thenAnswer(invocation -> {
                    Notice notice = invocation.getArgument(0);
                    ReflectionTestUtils.setField(notice, "id", 1L);
                    return notice;
                });

        NoticeResponse response = noticeManagementService.insert(request, "admin");

        assertThat(response.title()).isEqualTo("서비스 점검 안내");
        assertThat(response.content()).isEqualTo("점검 시간은 자정입니다.");
        assertThat(response.status()).isEqualTo(PublicationStatus.PUBLISHED);
        assertThat(response.pinned()).isTrue();
        assertThat(response.notifyUsers()).isTrue();
        assertThat(response.authorId()).isEqualTo("admin");
        assertThat(response.publishedAt()).isNotNull();
        ArgumentCaptor<InAppNotificationEvent> event = ArgumentCaptor.forClass(InAppNotificationEvent.class);
        verify(notificationOutbox).enqueue(event.capture());
        assertThat(event.getValue().type()).isEqualTo(InAppNotificationType.NOTICE);
        assertThat(event.getValue().sourceId()).isEqualTo(1L);
        assertThat(event.getValue().recipientUserId()).isNull();
    }

    @Test
    void 알림_옵션이_없으면_공개_공지사항만_등록한다() {
        CreateNoticeRequest request = CreateNoticeRequest.builder()
                .title("일반 공지")
                .content("안내 내용")
                .category(NoticeCategory.GENERAL)
                .published(true)
                .build();
        when(noticeRepository.save(any(Notice.class))).thenAnswer(invocation -> invocation.getArgument(0));

        NoticeResponse response = noticeManagementService.insert(request, "admin");

        assertThat(response.status()).isEqualTo(PublicationStatus.PUBLISHED);
        assertThat(response.notifyUsers()).isFalse();
        verifyNoInteractions(notificationOutbox);
    }

    @Test
    void 알림을_선택한_초안은_최초_게시할_때_한_번만_발행한다() {
        CreateNoticeRequest draft = CreateNoticeRequest.builder()
                .title("기존 제목")
                .content("기존 내용")
                .category(NoticeCategory.GENERAL)
                .notifyUsers(true)
                .build();
        ArgumentCaptor<Notice> saved = ArgumentCaptor.forClass(Notice.class);
        when(noticeRepository.save(any(Notice.class))).thenAnswer(invocation -> invocation.getArgument(0));
        NoticeResponse draftResponse = noticeManagementService.insert(draft, "admin");
        assertThat(draftResponse.status()).isEqualTo(PublicationStatus.DRAFT);
        assertThat(draftResponse.notifyUsers()).isTrue();
        verifyNoInteractions(notificationOutbox);
        verify(noticeRepository).save(saved.capture());
        Notice notice = saved.getValue();
        ReflectionTestUtils.setField(notice, "id", 1L);
        when(noticeRepository.findById(1L)).thenReturn(notice);
        UpdateNoticeRequest request = UpdateNoticeRequest.builder()
                .title("수정 제목")
                .content("수정 내용")
                .category(NoticeCategory.SERVICE)
                .status(PublicationStatus.PUBLISHED)
                .pinned(true)
                .build();

        NoticeResponse response = noticeManagementService.update(1L, request);
        notice.hide();
        noticeManagementService.update(1L, request);

        assertThat(response.title()).isEqualTo("수정 제목");
        assertThat(response.category()).isEqualTo(NoticeCategory.SERVICE);
        assertThat(response.status()).isEqualTo(PublicationStatus.PUBLISHED);
        assertThat(response.pinned()).isTrue();
        verify(notificationOutbox).enqueue(any(InAppNotificationEvent.class));
    }

    @Test
    void 공지사항_삭제는_보관_상태로_전환한다() {
        Notice notice = Notice.create("제목", "내용", NoticeCategory.GENERAL, "admin");
        notice.changePinned(true);
        when(noticeRepository.findById(1L)).thenReturn(notice);

        noticeManagementService.delete(1L);

        assertThat(notice.getStatus()).isEqualTo(PublicationStatus.ARCHIVED);
        assertThat(notice.isPinned()).isFalse();
    }
}

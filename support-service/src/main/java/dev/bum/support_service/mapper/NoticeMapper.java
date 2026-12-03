package dev.bum.support_service.mapper;

import dev.bum.common.service.support.notice.dto.NoticeResponse;
import dev.bum.support_service.jpa.notice.Notice;

public final class NoticeMapper {

    private NoticeMapper() {
    }

    public static NoticeResponse toResponse(Notice notice) {

        return NoticeResponse.builder()
                .noticeId(notice.getId())
                .title(notice.getTitle())
                .content(notice.getContent())
                .category(notice.getCategory())
                .status(notice.getStatus())
                .authorId(notice.getAuthorId())
                .pinned(notice.isPinned())
                .notifyUsers(notice.isNotifyUsers())
                .viewCount(notice.getViewCount())
                .publishedAt(notice.getPublishedAt())
                .createdAt(notice.getCreatedAt())
                .updatedAt(notice.getUpdatedAt())
                .build();
    }
}

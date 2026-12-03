package dev.bum.support_service.mapper;

import dev.bum.common.service.support.inquiry.dto.InquiryAnswerResponse;
import dev.bum.common.service.support.inquiry.dto.InquiryResponse;
import dev.bum.common.service.support.inquiry.dto.InquirySummaryResponse;
import dev.bum.support_service.jpa.inquiry.Inquiry;
import dev.bum.support_service.jpa.inquiry.InquiryAnswer;

public final class InquiryMapper {

    private InquiryMapper() {
    }

    public static InquiryResponse toResponse(Inquiry inquiry, InquiryAnswer answer) {

        return InquiryResponse.builder()
                .inquiryId(inquiry.getId())
                .requesterId(inquiry.getRequesterId())
                .category(inquiry.getCategory())
                .title(inquiry.getTitle())
                .content(inquiry.getContent())
                .status(inquiry.getStatus())
                .answer(answer == null ? null : toAnswerResponse(answer))
                .createdAt(inquiry.getCreatedAt())
                .updatedAt(inquiry.getUpdatedAt())
                .build();
    }

    public static InquirySummaryResponse toSummaryResponse(Inquiry inquiry) {

        return new InquirySummaryResponse(
                inquiry.getId(),
                inquiry.getRequesterId(),
                inquiry.getCategory(),
                inquiry.getTitle(),
                inquiry.getStatus(),
                inquiry.getCreatedAt(),
                inquiry.getUpdatedAt()
        );
    }

    private static InquiryAnswerResponse toAnswerResponse(InquiryAnswer answer) {

        return new InquiryAnswerResponse(
                answer.getId(),
                answer.getResponderId(),
                answer.getContent(),
                answer.getCreatedAt(),
                answer.getUpdatedAt()
        );
    }
}

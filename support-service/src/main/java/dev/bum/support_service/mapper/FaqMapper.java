package dev.bum.support_service.mapper;

import dev.bum.common.service.support.faq.dto.FaqResponse;
import dev.bum.support_service.jpa.faq.Faq;

public final class FaqMapper {

    private FaqMapper() {
    }

    public static FaqResponse toResponse(Faq faq) {

        return FaqResponse.builder()
                .faqId(faq.getId())
                .question(faq.getQuestion())
                .answer(faq.getAnswer())
                .category(faq.getCategory())
                .status(faq.getStatus())
                .displayOrder(faq.getDisplayOrder())
                .authorId(faq.getAuthorId())
                .createdAt(faq.getCreatedAt())
                .updatedAt(faq.getUpdatedAt())
                .build();
    }
}

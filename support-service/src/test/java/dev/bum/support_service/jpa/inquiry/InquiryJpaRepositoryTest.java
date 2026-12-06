package dev.bum.support_service.jpa.inquiry;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.support.inquiry.dto.InquirySummaryResponse;
import dev.bum.common.service.support.inquiry.enums.InquiryCategory;
import dev.bum.common.service.support.inquiry.enums.InquiryStatus;
import dev.bum.support_service.service.inquiry.InquiryManagementService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class InquiryJpaRepositoryTest {

    @Autowired
    private InquiryJpaRepository inquiryRepository;

    @Autowired
    private InquiryAnswerJpaRepository answerRepository;

    @Test
    void 관리자_문의_검색은_필터와_전체_건수를_페이지를_넘겨도_유지한다() {
        Inquiry first = inquiryRepository.save(Inquiry.create("user-a", InquiryCategory.REFUND, "Refund!", "A"));
        Inquiry second = inquiryRepository.save(Inquiry.create("user-b", InquiryCategory.REFUND, "B", "REFUND!"));
        inquiryRepository.save(Inquiry.create("other", InquiryCategory.REFUND, "Refunded", "C"));
        InquiryManagementService service = new InquiryManagementService(inquiryRepository, answerRepository);

        CustomPageResponse<InquirySummaryResponse> firstPage =
                service.select(InquiryStatus.WAITING, InquiryCategory.REFUND, " refund! ", 0, 1);
        CustomPageResponse<InquirySummaryResponse> secondPage =
                service.select(InquiryStatus.WAITING, InquiryCategory.REFUND, " refund! ", 1, 1);
        CustomPageResponse<InquirySummaryResponse> emptyPage =
                service.select(InquiryStatus.WAITING, InquiryCategory.REFUND, " refund! ", 2, 1);

        assertThat(firstPage.getContent()).extracting(InquirySummaryResponse::inquiryId).containsExactly(first.getId());
        assertThat(secondPage.getContent()).extracting(InquirySummaryResponse::inquiryId).containsExactly(second.getId());
        assertThat(emptyPage.getContent()).isEmpty();
        assertThat(emptyPage.getPage().getTotalElements()).isEqualTo(2);
        assertThat(emptyPage.getPage().getTotalPages()).isEqualTo(2);
    }

    @Test
    void 문의와_하나의_관리자_답변을_저장한다() {
        Inquiry inquiry = inquiryRepository.saveAndFlush(
                Inquiry.create("user1", InquiryCategory.REFUND, "환불 문의", "환불은 언제 되나요?")
        );
        InquiryAnswer answer = answerRepository.saveAndFlush(
                InquiryAnswer.create(inquiry, "admin1", "환불 처리 중입니다.")
        );

        var selected = answerRepository.findByInquiryId(inquiry.getId()).orElseThrow();

        assertThat(selected.getId()).isEqualTo(answer.getId());
        assertThat(selected.getInquiry().getId()).isEqualTo(inquiry.getId());
        assertThat(selected.getResponderId()).isEqualTo("admin1");
    }
}

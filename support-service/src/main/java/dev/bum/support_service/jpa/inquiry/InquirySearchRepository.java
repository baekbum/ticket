package dev.bum.support_service.jpa.inquiry;

import dev.bum.common.service.support.inquiry.enums.InquiryCategory;
import dev.bum.common.service.support.inquiry.enums.InquiryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface InquirySearchRepository {

    Page<Inquiry> selectByCond(InquiryStatus status, InquiryCategory category, String keyword, Pageable pageable);
}

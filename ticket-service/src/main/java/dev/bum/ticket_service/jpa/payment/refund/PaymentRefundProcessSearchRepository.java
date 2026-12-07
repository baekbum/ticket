package dev.bum.ticket_service.jpa.payment.refund;

import dev.bum.common.service.ticket.payment.dto.PaymentRefundProcessCondRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface PaymentRefundProcessSearchRepository {

    Page<PaymentRefundProcess> selectByCond(PaymentRefundProcessCondRequest cond, Pageable pageable);
}

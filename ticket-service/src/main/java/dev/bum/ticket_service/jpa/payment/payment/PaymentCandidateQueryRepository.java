package dev.bum.ticket_service.jpa.payment.payment;

import dev.bum.common.service.ticket.payment.enums.PaymentMethod;
import dev.bum.common.service.ticket.payment.enums.PaymentStatus;
import io.micrometer.observation.annotation.Observed;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface PaymentCandidateQueryRepository {

    List<Long> findDepositReminderCandidateIds(
            Long afterId, PaymentMethod method, PaymentStatus status, LocalDateTime now, LocalDateTime endOfDay,
            Pageable pageable
    );

    List<Long> findGatewayExpirationCandidateIds(
            LocalDateTime now, Long afterId, PaymentMethod method, Collection<PaymentStatus> statuses, Pageable pageable
    );

    @Observed(name = "ticket.repository.payment.find-expired-payment-ids", contextualName = "ticket repository payment find expired payment ids")
    List<Long> findExpiredPaymentIds(
            Collection<PaymentStatus> statuses, PaymentMethod bankTransferMethod, PaymentStatus waitingDepositStatus,
            LocalDateTime now, Pageable pageable
    );
}

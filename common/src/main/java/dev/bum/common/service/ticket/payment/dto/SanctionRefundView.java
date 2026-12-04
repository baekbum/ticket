package dev.bum.common.service.ticket.payment.dto;

import dev.bum.common.service.ticket.payment.enums.BankCompany;
import lombok.Builder;

@Builder
public record SanctionRefundView(
        Status status,
        int refundAmount,
        BankCompany bank,
        String accountNumberMasked,
        String failureReason
) {
    public enum Status {
        ACCOUNT_REQUIRED, READY, CONFIRMATION_REQUIRED, FAILED, COMPLETED
    }
}

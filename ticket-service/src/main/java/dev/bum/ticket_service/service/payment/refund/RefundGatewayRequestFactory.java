package dev.bum.ticket_service.service.payment.refund;

import dev.bum.common.service.paymentgateway.refund.GatewayPaymentRefundRequest;
import dev.bum.common.service.ticket.payment.enums.PaymentMethod;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundProcess;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundSnapshot;

import java.math.BigDecimal;

final class RefundGatewayRequestFactory {
    private RefundGatewayRequestFactory() {}

    static GatewayPaymentRefundRequest from(PaymentRefundProcess process, long merchantId, RefundAccountCipher cipher) {
        PaymentRefundSnapshot snapshot = process.getRefund().getSnapshot();
        return GatewayPaymentRefundRequest.builder()
                .merchantId(merchantId)
                .buyerReference(process.getReservation().getUserId())
                .amount(BigDecimal.valueOf(snapshot.getRefundAmount()))
                .refundBankCompany(snapshot.getRefundBankCompany())
                .refundAccountNumber(process.getPayment().getMethod() == PaymentMethod.BANK_TRANSFER
                        ? cipher.decrypt(snapshot.getRefundAccountCiphertext()) : null)
                .refundAccountHolder(snapshot.getRefundAccountHolder())
                .build();
    }
}

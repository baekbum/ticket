package dev.bum.ticket_service.service.checkout.payment.card;

import dev.bum.common.service.ticket.payment.dto.PaymentResponse;
import dev.bum.ticket_service.feign.paymentgateway.GatewayPaymentPrepareRequest;
import lombok.Builder;

@Builder
public record CardCheckoutPreparation(
        GatewayPaymentPrepareRequest request,
        String pgPaymentId,
        PaymentResponse payment
) { }

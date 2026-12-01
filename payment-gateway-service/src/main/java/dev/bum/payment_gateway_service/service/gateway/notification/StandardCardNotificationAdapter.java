package dev.bum.payment_gateway_service.service.gateway.notification;

import dev.bum.common.service.paymentgateway.notification.CardPaymentNotification;
import dev.bum.common.service.paymentgateway.notification.CardPaymentNotificationResponse;
import dev.bum.payment_gateway_service.feign.MerchantNotificationFeignClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.net.URI;

@Service
@RequiredArgsConstructor
public class StandardCardNotificationAdapter implements MerchantCardNotificationAdapter {

    // 가맹점에 공통 금융 통보를 전달한다.
    private final MerchantNotificationFeignClient client;

    /**
     * URL을 인자로 받아 경로를 덧붙이지 않고, 모든 가맹점에 같은 DTO와 헤더를 전송한다.
     */
    @Override
    public boolean send(URI url, String serviceToken, CardPaymentNotification notification) {

        notification.validateContract();

        CardPaymentNotificationResponse response = client.card(
                MerchantNotificationFeignClient.requestTarget(url), serviceToken,
                notification.eventId(), notification.pgPaymentId(), notification);

        if (response == null || !response.matches(notification)) {
            throw new IllegalStateException("가맹점 통보 응답이 원래 이벤트와 일치하지 않습니다.");
        }

        return response.outcome() == CardPaymentNotificationResponse.Outcome.ACCEPTED;
    }
}

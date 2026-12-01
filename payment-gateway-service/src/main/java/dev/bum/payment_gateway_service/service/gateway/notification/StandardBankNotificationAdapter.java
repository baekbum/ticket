package dev.bum.payment_gateway_service.service.gateway.notification;

import dev.bum.common.service.paymentgateway.notification.*;
import org.springframework.http.ResponseEntity;
import dev.bum.payment_gateway_service.feign.MerchantNotificationFeignClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.net.URI;

@Service
@RequiredArgsConstructor
public class StandardBankNotificationAdapter {

    // 가맹점에 공통 금융 통보를 전달한다.
    private final MerchantNotificationFeignClient client;

    /**
     * 같은 등록 URL로 취소 성공/거절을 통보한다. 기존 입금 DTO와는 표준 이벤트 헤더로 구분한다.
     */
    public BankCancellationNotificationResponse sendCancellation(
            URI url,
            String token,
            BankCancellationNotification notification
    ) {

        notification.validateContract();
        ResponseEntity<BankCancellationNotificationResponse> received = client.cancellation(
                MerchantNotificationFeignClient.requestTarget(url), token,
                notification.eventId(), BankCancellationNotification.EVENT_TYPE, notification.pgPaymentId(), notification);
        BankCancellationNotificationResponse response = received.getBody();

        if (received.getStatusCode().value() != 200 || response == null || !response.matches(notification)) {
            throw new IllegalStateException("가맹점 취소 결과 응답이 최초 이벤트와 일치하지 않습니다.");
        }

        return response;
    }

    /**
     * 동일 이벤트·최초 입금만 전송하고 응답의 거래/가맹점/계좌/금액을 확인한다.
     */
    public BankDepositNotificationResponse.Outcome send(URI url, String token, BankDepositNotification notification) {

        notification.validateContract();
        BankDepositNotificationResponse response = client.deposit(
                MerchantNotificationFeignClient.requestTarget(url), token,
                notification.eventId(), notification.pgPaymentId(), notification);

        if (response == null || !response.matches(notification)) {
            throw new IllegalStateException("가맹점 입금 통보 응답이 최초 이벤트와 일치하지 않습니다.");
        }

        return response.outcome();
    }
}

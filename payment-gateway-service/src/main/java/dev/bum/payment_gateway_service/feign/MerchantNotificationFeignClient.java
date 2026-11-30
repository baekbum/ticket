package dev.bum.payment_gateway_service.feign;

import dev.bum.common.service.paymentgateway.notification.BankCancellationNotification;
import dev.bum.common.service.paymentgateway.notification.BankCancellationNotificationResponse;
import dev.bum.common.service.paymentgateway.notification.BankDepositNotification;
import dev.bum.common.service.paymentgateway.notification.BankDepositNotificationResponse;
import dev.bum.common.service.paymentgateway.notification.CardPaymentNotification;
import dev.bum.common.service.paymentgateway.notification.CardPaymentNotificationResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.net.URI;

@FeignClient(name = "merchant-notification-client", url = "http://127.0.0.1")
public interface MerchantNotificationFeignClient {

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    BankDepositNotificationResponse deposit(
            URI url,
            @RequestHeader("X-Service-Token") String token,
            @RequestHeader("X-PG-Event-Id") String eventId,
            @RequestHeader("X-PG-Payment-Id") String paymentId,
            @RequestBody BankDepositNotification notification
    );

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<BankCancellationNotificationResponse> cancellation(
            URI url,
            @RequestHeader("X-Service-Token") String token,
            @RequestHeader("X-PG-Event-Id") String eventId,
            @RequestHeader("X-PG-Event-Type") String eventType,
            @RequestHeader("X-PG-Payment-Id") String paymentId,
            @RequestBody BankCancellationNotification notification
    );

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    CardPaymentNotificationResponse card(
            URI url,
            @RequestHeader("X-Service-Token") String token,
            @RequestHeader("X-PG-Event-Id") String eventId,
            @RequestHeader("X-PG-Payment-Id") String paymentId,
            @RequestBody CardPaymentNotification notification
    );

    static URI requestTarget(URI url) {
        // Feign trims a final slash from the target string and omits an empty query from the request.
        return url.getRawPath().endsWith("/") ? URI.create(url + "?") : url;
    }
}

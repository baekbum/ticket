package dev.bum.payment_gateway_service.service.gateway.notification;

import dev.bum.common.service.paymentgateway.notification.CardPaymentNotification;
import dev.bum.common.service.paymentgateway.notification.GatewayPaymentNotification;
import dev.bum.payment_gateway_service.jpa.merchant.MerchantNotificationEndpoint;
import dev.bum.payment_gateway_service.jpa.merchant.MerchantNotificationEndpointJpaRepository;
import dev.bum.payment_gateway_service.dto.gateway.MerchantNotificationTarget;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;

@Service
@RequiredArgsConstructor
public class MerchantNotificationTargetResolver {

    // 가맹점 ID와 대상 키로 소유 관계를 제한하는 DB 등록 설정.
    private final MerchantNotificationEndpointJpaRepository endpoints;
    // 전송 직전에만 발신 인증값을 복호화한다.
    private final MerchantNotificationTokenCipher cipher;

    @Value("${APP_MERCHANTS_NOTIFICATIONS_REQUIRE_HTTPS:${app.merchants.notifications.require-https:false}}")
    private boolean requireHttps;

    @Value("${APP_MERCHANTS_NOTIFICATIONS_INTERNAL_TICKET_ID:${app.merchants.notifications.internal-ticket-id:0}}")
    private long internalTicketMerchantId;

    /**
     * 결제 요청이 제공한 URL 대신 등록된 계약·대상 키에서 전체 수신 URL을 해석한다.
     */
    @Transactional(readOnly = true)
    public MerchantNotificationTarget resolve(Long merchantId, String contract, String targetKey) {

        if (!GatewayPaymentNotification.CONTRACT.equals(contract) && !CardPaymentNotification.CONTRACT.equals(contract)) {
            throw new IllegalArgumentException("지원하지 않는 가맹점 통보 규격입니다.");
        }

        MerchantNotificationEndpoint target = endpoints.findByMerchantMerchantIdAndTargetKey(merchantId, targetKey)
                .filter(MerchantNotificationEndpoint::isActive)
                .orElseThrow(() -> new IllegalArgumentException("사용 가능한 가맹점 통보 대상 설정이 필요합니다."));

        URI url = validateUrl(target.getNotificationUrl());
        if (requireHttps && !"https".equals(url.getScheme()) && !isInternalTicketTarget(merchantId, url)) {
            throw new IllegalArgumentException("운영 환경의 가맹점 통보 주소는 HTTPS여야 합니다.");
        }
        return MerchantNotificationTarget.builder()
                .url(url)
                .serviceToken(cipher.decrypt(target.getServiceTokenCiphertext()))
                .build();
    }

    // 등록된 티켓 가맹점의 두 내부 통보 경로에만 HTTP를 허용한다.
    private boolean isInternalTicketTarget(Long merchantId, URI url) {
        if (internalTicketMerchantId <= 0 || !Long.valueOf(internalTicketMerchantId).equals(merchantId)
                || !"ticket-service".equals(url.getHost()) || url.getPort() != 8080) {
            return false;
        }
        return "/api/v1/payments/internal/gateway/notifications".equals(url.getRawPath())
                || "/api/v1/payments/internal/gateway/card/notifications".equals(url.getRawPath());
    }

    /**
     * 등록·조회 시 모두 전체 HTTP API 주소를 검증하고 사용자 정보나 우회 주소를 거절한다.
     */
    public static URI validateUrl(String url) {

        if (url == null || url.isBlank() || url.length() > 2048) {
            throw new IllegalArgumentException("가맹점 통보 대상 주소가 올바르지 않습니다.");
        }

        URI uri;

        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("가맹점 통보 대상 주소가 올바르지 않습니다.");
        }

        if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                || uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("가맹점 통보 대상 주소가 올바르지 않습니다.");
        }

        return uri;
    }
}

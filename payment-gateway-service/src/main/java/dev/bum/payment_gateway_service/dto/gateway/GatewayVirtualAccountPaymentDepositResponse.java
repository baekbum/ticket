package dev.bum.payment_gateway_service.dto.gateway;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.bum.common.service.ticket.payment.enums.BankCompany;
import dev.bum.payment_gateway_service.dto.bank.BankVirtualAccountDepositResponse;
import dev.bum.payment_gateway_service.jpa.gateway.GatewayPayment;
import dev.bum.payment_gateway_service.jpa.gateway.GatewayPaymentStatus;
import dev.bum.payment_gateway_service.jpa.virtualAccount.VirtualAccountPaymentStatus;

import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Builder
public record GatewayVirtualAccountPaymentDepositResponse(
        // PG가 발급한 거래 식별자.
        @JsonInclude(JsonInclude.Include.NON_NULL) String pgPaymentId,

        // 금융 내부 번호가 아닌 소유 가맹점의 결제번호.
        String paymentNo,

        // 입금 은행 코드.
        BankCompany bankCompany,

        // 입금 은행명.
        String bankName,

        // 입금 계좌.
        String accountNumber,

        // 최초 입금자.
        String depositorName,

        // 최초 입금 금액.
        BigDecimal amount,

        // 은행의 금융 상태.
        VirtualAccountPaymentStatus status,

        // 발급 당시 입금 기한.
        LocalDateTime expiresAt,

        // 최초 은행 입금 시각.
        LocalDateTime depositedAt,

        // PG 거래 상태. 은행 상태 및 통보 상태와 다르다.
        @JsonInclude(JsonInclude.Include.NON_NULL) GatewayPaymentStatus pgStatus,

        // 통보 Outbox의 현재 전달 상태.
        @JsonInclude(JsonInclude.Include.NON_NULL) String notificationStatus,

        // 금융/통보 상태와 별도로 표시할 안내 문구.
        String message
) {

    // 금융 결과와 PG 확정 결과를 분리해 반환한다.
    public static GatewayVirtualAccountPaymentDepositResponse from(
            GatewayPayment payment,
            BankVirtualAccountDepositResponse bank,
            String notificationStatus
    ) {

        return GatewayVirtualAccountPaymentDepositResponse.builder()
                .pgPaymentId(payment.getPgPaymentId())
                .paymentNo(payment.getMerchantPaymentNo())
                .bankCompany(bank.bankCompany())
                .bankName(bank.bankName())
                .accountNumber(bank.accountNumber())
                .depositorName(bank.depositorName())
                .amount(bank.amount())
                .status(bank.status())
                .expiresAt(bank.expiresAt())
                .depositedAt(bank.depositedAt())
                .pgStatus(payment.getStatus())
                .notificationStatus(notificationStatus)
                .message("최초 입금 정보가 확인되었습니다.")
                .build();
    }
}

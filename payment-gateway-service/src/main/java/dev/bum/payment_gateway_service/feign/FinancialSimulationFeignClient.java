package dev.bum.payment_gateway_service.feign;

import dev.bum.common.service.paymentgateway.refund.*;
import dev.bum.payment_gateway_service.dto.bank.*;
import dev.bum.payment_gateway_service.dto.card.*;
import dev.bum.payment_gateway_service.dto.virtualAccount.*;
import dev.bum.payment_gateway_service.security.FinancialSimulationAuthenticationFilter;
import dev.bum.payment_gateway_service.security.FinancialSimulationToken;
import feign.RequestInterceptor;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.net.URI;

@FeignClient(name = "financial-simulation-client", url = "http://127.0.0.1",
        configuration = FinancialSimulationFeignClient.Authentication.class)
public interface FinancialSimulationFeignClient {

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<BankAccountIssueGateResponse> closeAccountIssue(URI url, @RequestBody BankVirtualAccountIssueRequest request);

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<FinancialCardApprovalGateResponse> closeCardApproval(URI url, @RequestBody FinancialCardApprovalGateRequest request);

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<FinancialCardApprovalResponse> approveCard(URI url, @RequestBody FinancialCardApproveRequest request);

    @PostMapping
    ResponseEntity<FinancialCardApprovalResponse> cancelCard(URI url);

    @GetMapping
    ResponseEntity<FinancialCardApprovalResponse> cardStatus(URI url);

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<BankVirtualAccountIssueResponse> issueAccount(URI url, @RequestBody BankVirtualAccountIssueRequest request);

    @GetMapping
    ResponseEntity<BankVirtualAccountIssueResponse> accountStatus(URI url);

    @GetMapping
    ResponseEntity<BankVirtualAccountDepositResponse> depositStatus(URI url);

    @PostMapping
    ResponseEntity<BankVirtualAccountDepositResponse> rejectDeposit(URI url);

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<BankVirtualAccountCancellationResult> cancelAccount(
            URI url,
            @RequestHeader("X-PG-Event-Id") String eventId,
            @RequestBody BankVirtualAccountCancelRequest request
    );

    @GetMapping
    ResponseEntity<BankVirtualAccountCancelResponse> cancellationStatus(URI url);

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<PaymentRefundResult> refundCard(URI url, @RequestBody CardRefundCommand request);

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<BankRefundResult> refundBank(URI url, @RequestBody BankRefundCommand request);

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<BankDepositAcknowledgement> notifyDeposit(
            URI url,
            @RequestHeader("X-PG-Event-Id") String eventId,
            @RequestBody BankDepositEvent request
    );

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<BankExpirationAcknowledgement> notifyExpiration(
            URI url,
            @RequestHeader("X-PG-Event-Id") String eventId,
            @RequestBody BankExpirationEvent request
    );

    class Authentication {

        @Bean
        RequestInterceptor financialToken(FinancialSimulationToken token) {

            return request -> request.header(FinancialSimulationAuthenticationFilter.TOKEN_HEADER, token.value());
        }
    }
}

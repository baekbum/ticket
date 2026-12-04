package dev.bum.ticket_service.service.checkout;

import dev.bum.ticket_service.service.checkout.payment.virtualAccount.VirtualAccountIssuanceCheckoutCommandService;
import dev.bum.ticket_service.service.checkout.payment.virtualAccount.VirtualAccountIssuanceCheckoutService;
import dev.bum.ticket_service.service.checkout.payment.virtualAccount.VirtualAccountIssuePreparation;

import dev.bum.common.service.ticket.payment.dto.PaymentResponse;
import dev.bum.common.service.ticket.payment.enums.*;
import dev.bum.ticket_service.exception.payment.GatewayAccountIssueUnconfirmedException;
import dev.bum.ticket_service.feign.paymentgateway.*;
import dev.bum.ticket_service.service.checkout.payment.*;
import feign.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.*;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VirtualAccountIssuanceCheckoutRetryTest {
    @Mock VirtualAccountIssuanceCheckoutCommandService commands;
    @Mock PaymentGatewayTransactionClient gateway;
    @InjectMocks VirtualAccountIssuanceCheckoutService issuance;
    final String id = "20261112550e8400-e29b-41d4-a716-446655440000";
    final GatewayPaymentPrepareRequest request = GatewayPaymentPrepareRequest.builder()
            .merchantId(1L)
            .paymentNo("PAY-1")
            .buyerReference("owner")
            .paymentMethod(PaymentMethod.BANK_TRANSFER)
            .amount(BigDecimal.valueOf(100))
            .expiresAt(LocalDateTime.of(2026, 11, 13, 23, 59, 59))
            .bankCompany(BankCompany.KB)
            .build();
    final PaymentResponse local = PaymentResponse.builder().paymentNo("PAY-1").pgPaymentId(id)
            .method(PaymentMethod.BANK_TRANSFER).build();

    @Test void theFourthPrepareAttemptMaySucceedWithoutIssuingAnAccount() {
        GatewayPaymentPrepareResponse prepared = mock(GatewayPaymentPrepareResponse.class);
        when(commands.findPreparation("PAY-1")).thenReturn(preparation(null, true));
        when(gateway.prepare(request)).thenThrow(httpFailure(503), httpFailure(502), httpFailure(504)).thenReturn(prepared);
        when(commands.prepared("PAY-1", prepared)).thenReturn(local);

        assertThat(issuance.prepare("PAY-1")).isSameAs(local);

        verify(gateway, times(4)).prepare(request);
        verify(gateway, never()).issue(anyString(), any());
        verify(commands, times(4)).findPreparation("PAY-1");
    }

    @Test void aReadTimeoutRetriesTheSameAlreadyPreparedPgPayment() {
        GatewayAccountIssueResponse issued = mock(GatewayAccountIssueResponse.class);
        when(commands.findPreparation("PAY-1")).thenReturn(preparation(id, true));
        RuntimeException timeout = new RetryableException(-1, "timeout", Request.HttpMethod.POST,
                new SocketTimeoutException("response lost"), (Long) null, httpRequest());
        when(gateway.issue(eq(id), any())).thenThrow(timeout).thenReturn(issued);
        when(commands.issued("PAY-1", issued)).thenReturn(local);
        assertThat(issuance.issue("PAY-1")).isSameAs(local);
        verify(gateway, never()).prepare(any());
        ArgumentCaptor<GatewayAccountIssueRequest> payloads = ArgumentCaptor.forClass(GatewayAccountIssueRequest.class);
        verify(gateway, times(2)).issue(eq(id), payloads.capture());
        assertThat(payloads.getAllValues().stream().distinct()).hasSize(1);
    }

    @Test void aTransientLocalCommitFailureReloadsThePgIdBeforeRetrying() {
        GatewayAccountIssueResponse issued = mock(GatewayAccountIssueResponse.class);
        when(commands.findPreparation("PAY-1")).thenReturn(preparation(id, true));
        when(gateway.issue(eq(id), any())).thenReturn(issued);
        when(commands.issued("PAY-1", issued)).thenThrow(new CannotAcquireLockException("temporary lock"))
                .thenReturn(local);
        assertThat(issuance.issue("PAY-1")).isSameAs(local);
        verify(gateway, never()).prepare(any());
        verify(gateway, times(2)).issue(eq(id), any());
        verify(commands, times(2)).findPreparation("PAY-1");
    }

    @Test void issueRequiresAnExplicitlyPreparedPaymentAndDoesNotPrepareImplicitly() {
        when(commands.findPreparation("PAY-1")).thenReturn(preparation(null, true));

        assertThatThrownBy(() -> issuance.issue("PAY-1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("가상계좌 발급 전에 PG 거래 준비가 필요합니다.");

        verify(commands).findPreparation("PAY-1");
        verifyNoInteractions(gateway);
    }

    @Test void prepareReplaysTheCommittedPgIdEvenWhileAccountIssuanceIsPending() {
        when(commands.findPreparation("PAY-1")).thenReturn(preparation(id, true));

        assertThat(issuance.prepare("PAY-1")).isSameAs(local);

        verifyNoInteractions(gateway);
    }

    @Test void transientPrepareCommitFailureRetriesTheSameOriginalTerms() {
        GatewayPaymentPrepareResponse prepared = mock(GatewayPaymentPrepareResponse.class);
        when(commands.findPreparation("PAY-1")).thenReturn(preparation(null, true));
        when(gateway.prepare(request)).thenReturn(prepared);
        when(commands.prepared("PAY-1", prepared)).thenThrow(new CannotAcquireLockException("temporary lock"))
                .thenReturn(local);

        assertThat(issuance.prepare("PAY-1")).isSameAs(local);

        verify(gateway, times(2)).prepare(request);
        verify(gateway, never()).issue(anyString(), any());
        verify(commands, times(2)).findPreparation("PAY-1");
    }

    @Test void aPermanentLocalWriteFailureIsNotRetried() {
        GatewayAccountIssueResponse issued = mock(GatewayAccountIssueResponse.class);
        when(commands.findPreparation("PAY-1")).thenReturn(preparation(id, true));
        when(gateway.issue(eq(id), any())).thenReturn(issued);
        DataIntegrityViolationException failure = new DataIntegrityViolationException("different account");
        when(commands.issued("PAY-1", issued)).thenThrow(failure);
        assertThatThrownBy(() -> issuance.issue("PAY-1")).isSameAs(failure);
        verify(gateway).issue(eq(id), any());
        verify(commands).findPreparation("PAY-1");
    }

    @Test void aCompletedPaymentReturnsItsExistingResultWithoutAnotherHttpRequest() {
        when(commands.findPreparation("PAY-1")).thenReturn(preparation(id, false));
        assertThat(issuance.issue("PAY-1")).isSameAs(local);
        verifyNoInteractions(gateway);
    }

    @Test void interruptionStopsFurtherAttemptsAndPreservesTheInterruptFlag() {
        when(commands.findPreparation("PAY-1")).thenReturn(preparation(id, true));
        when(gateway.issue(eq(id), any())).thenThrow(httpFailure(503));
        try {
            Thread.currentThread().interrupt();
            assertThatThrownBy(() -> issuance.issue("PAY-1")).isInstanceOf(GatewayAccountIssueUnconfirmedException.class);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            verify(gateway).issue(eq(id), any());
        } finally { Thread.interrupted(); }
    }

    VirtualAccountIssuePreparation preparation(String pgId, boolean pending) {
        return new VirtualAccountIssuePreparation(request, pgId, pending, local);
    }

    FeignException httpFailure(int code) {
        return FeignException.errorStatus("gateway", Response.builder().status(code).reason("failure")
                .request(httpRequest()).headers(Map.of()).body("{}", StandardCharsets.UTF_8).build());
    }

    Request httpRequest() {
        return Request.create(Request.HttpMethod.POST, "http://pg/issue", Map.of(), null, StandardCharsets.UTF_8, null);
    }
}

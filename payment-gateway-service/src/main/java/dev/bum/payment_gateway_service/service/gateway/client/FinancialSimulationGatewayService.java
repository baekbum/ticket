package dev.bum.payment_gateway_service.service.gateway.client;

import dev.bum.payment_gateway_service.dto.bank.*;
import dev.bum.payment_gateway_service.dto.card.*;
import dev.bum.payment_gateway_service.dto.virtualAccount.*;
import dev.bum.payment_gateway_service.exception.FinancialProviderResponseException;
import dev.bum.payment_gateway_service.exception.GatewayPaymentConflictException;
import dev.bum.payment_gateway_service.exception.FinancialApprovalRejectedException;
import dev.bum.payment_gateway_service.feign.FinancialSimulationFeignClient;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NEVER)
public class FinancialSimulationGatewayService {

    // 금융 컨트롤러를 기존 HTTP 계약으로 호출한다.
    private final FinancialSimulationFeignClient client;
    // 같은 애플리케이션의 실제 HTTP 포트를 요청 시점에 확인한다.
    private final Environment environment;
    // 운영 설정으로만 지정하는 고정 대상. 비어 있으면 현재 PG의 loopback 주소를 사용한다.
    @Value("${app.financial-simulation.base-url:}")
    private String configuredBaseUrl;

    /**
     * 기존 발급 결과와 새 발급 차단 여부를 확인한다.
     */
    public BankAccountIssueGateResponse closeGatewayAccountIssue(BankVirtualAccountIssueRequest request) {

        BankAccountIssueGateResponse result = receive(
                () -> client.closeAccountIssue(uri("banks", "virtual-accounts", "gateway", "close-issue"), request),
                false, FinancialProviderResponseException::new
        );

        if (!request.equals(result.request()) || result.closed() == (result.account() != null)) {
            throw new FinancialProviderResponseException();
        }

        if (result.account() != null && (!request.pgPaymentId().equals(result.account().pgPaymentId())
                || request.bankCompany() != result.account().bankCompany() || result.account().amount() == null
                || request.amount().compareTo(result.account().amount()) != 0
                || !request.expiresAt().equals(result.account().expiresAt()))) {
            throw new FinancialProviderResponseException();
        }

        return result;
    }

    /**
     * 기존 카드 승인을 확인하고 후속 승인이 차단되었는지 검증한다.
     */
    public FinancialCardApprovalGateResponse closeGatewayCardApproval(FinancialCardApprovalGateRequest request) {

        FinancialCardApprovalGateResponse result = receive(
                () -> client.closeCardApproval(uri("cards", "gateway", "close-approval"), request),
                false, FinancialProviderResponseException::new
        );

        if (!request.equals(result.request()) || result.closed() == (result.approval() != null)) {
            throw new FinancialProviderResponseException();
        }

        return result;
    }

    /**
     * PG가 검증한 원거래로 카드사 원승인을 한 번 요청한다.
     */
    public FinancialCardApprovalResponse approveGatewayCard(FinancialCardApproveRequest request) {

        return receive(() -> client.approveCard(uri("cards", "gateway", "approve"), request), false, this::cardFailure);
    }

    /**
     * 확정 업무 거절에 대한 원승인 보상을 같은 PG 식별자로 멱등 요청한다.
     */
    public FinancialCardApprovalResponse cancelGatewayCard(String pgPaymentId) {

        return receive(() -> client.cancelCard(uri("cards", "gateway", pgPaymentId, "cancel")), false, this::cardFailure);
    }

    /**
     * 응답 유실이나 PG 저장 실패 후 원승인 금융 사실을 조회한다.
     */
    public Optional<FinancialCardApprovalResponse> gatewayCardStatus(String pgPaymentId) {

        return Optional.ofNullable(receive(
                () -> client.cardStatus(uri("cards", "gateway", pgPaymentId)), true, this::cardFailure));
    }

    /**
     * 저장된 PG 원거래의 계좌 발급 결과를 받는다.
     */
    public BankVirtualAccountIssueResponse issueGatewayAccount(BankVirtualAccountIssueRequest request) {

        return receive(
                () -> client.issueAccount(uri("banks", "virtual-accounts", "gateway", "issue"), request),
                false, failure -> bankFailure(failure, "은행에서 같은 PG 거래의 발급 요청을 거절했습니다.")
        );
    }

    /**
     * 같은 PG 식별자로 은행의 기존 발급 결과를 확인한다.
     */
    public Optional<BankVirtualAccountIssueResponse> gatewayAccountStatus(String pgPaymentId) {

        return Optional.ofNullable(receive(
                () -> client.accountStatus(uri("banks", "virtual-accounts", "gateway", pgPaymentId)),
                true, FinancialProviderResponseException::new
        ));
    }

    /**
     * 응답 유실이나 PG 확정 실패 후 최초 은행 입금을 다시 조회한다.
     */
    public Optional<BankVirtualAccountDepositResponse> gatewayDepositStatus(String pgPaymentId) {

        return Optional.ofNullable(receive(
                () -> client.depositStatus(uri("banks", "virtual-accounts", "gateway", pgPaymentId, "deposit")),
                true, this::depositFailure
        ));
    }

    /**
     * 취소 예매의 입금에 대해 실제 반환 없이 은행 계좌 상태만 정리한다.
     */
    public BankVirtualAccountDepositResponse rejectGatewayDeposit(String pgPaymentId) {

        return receive(
                () -> client.rejectDeposit(uri("banks", "virtual-accounts", "gateway", pgPaymentId, "reject-deposit")),
                false, this::depositFailure
        );
    }

    /**
     * 같은 PG 원거래의 입금 전 계좌 취소를 은행의 별도 트랜잭션으로 요청한다.
     */
    public BankVirtualAccountCancelResponse cancelGatewayAccount(BankVirtualAccountCancelRequest request) {

        BankVirtualAccountCancellationResult result = requestGatewayCancellation(request);

        if (!"CANCELLED".equals(result.outcome())) {
            throw new GatewayPaymentConflictException("은행에서 취소 요청을 거절했습니다.");
        }

        return result.account();
    }

    /**
     * Outbox의 동일 취소 요청을 보내고 성공과 업무 거절을 구분한다.
     */
    public BankVirtualAccountCancellationResult requestGatewayCancellation(BankVirtualAccountCancelRequest request) {

        BankVirtualAccountCancellationResult result = receive(
                () -> client.cancelAccount(uri("banks", "virtual-accounts", "gateway", "cancel"),
                        request.pgPaymentId() + ":CANCEL:INITIAL", request),
                false, FinancialProviderResponseException::new
        );

        if (!result.matches(request)) {
            throw new FinancialProviderResponseException();
        }

        return result;
    }

    /**
     * 은행에 이미 커밋된 취소만 조회한다.
     */
    public Optional<BankVirtualAccountCancelResponse> gatewayCancellationStatus(String pgPaymentId) {

        return Optional.ofNullable(receive(
                () -> client.cancellationStatus(uri("banks", "virtual-accounts", "gateway", pgPaymentId, "cancellation")),
                true, failure -> bankFailure(failure, "은행 원계좌가 취소 조건과 일치하지 않습니다.")
        ));
    }

    /**
     * 200 응답과 본문을 확인하고 조회 전용 404를 빈 결과로 처리한다.
     */
    private <T> T receive(
            Supplier<ResponseEntity<T>> call,
            boolean allowMissing,
            Function<FeignException, RuntimeException> onError
    ) {

        try {
            ResponseEntity<T> received = call.get();
            T result = received.getBody();

            if (received.getStatusCode().value() != 200 || result == null) {
                throw new FinancialProviderResponseException();
            }

            return result;
        } catch (FeignException failure) {
            if (allowMissing && failure.status() == 404) {
                return null;
            }

            throw onError.apply(failure);
        }
    }

    /**
     * 카드사의 확정 거절과 결과 확인 불가를 구분한다.
     */
    private RuntimeException cardFailure(FeignException failure) {

        if (failure.status() == 400) {
            return new FinancialApprovalRejectedException();
        }

        if (failure.status() == 409) {
            return new GatewayPaymentConflictException("동일 PG 거래의 카드 승인 요청이 일치하지 않습니다.");
        }

        return new FinancialProviderResponseException(failure);
    }

    /**
     * 은행의 입금 조건 거절을 보존한다.
     */
    private RuntimeException depositFailure(FeignException failure) {

        return bankFailure(failure, "은행의 입금 요청이 최초 거래 또는 계좌 조건과 일치하지 않습니다.");
    }

    /**
     * 은행의 확정 업무 거절과 통신 실패를 구분한다.
     */
    private RuntimeException bankFailure(FeignException failure, String conflictMessage) {

        if (failure.status() == 400 || failure.status() == 409) {
            return new GatewayPaymentConflictException(conflictMessage);
        }

        return new FinancialProviderResponseException(failure);
    }

    /**
     * 서버 고정 설정과 인코딩한 금융 경로로 대상을 결정한다.
     */
    private URI uri(String... path) {

        String baseUrl = configuredBaseUrl;

        if (baseUrl == null || baseUrl.isBlank()) {
            int port = environment.getProperty("local.server.port", Integer.class,
                    environment.getProperty("server.port", Integer.class, 8099));
            baseUrl = "http://127.0.0.1:" + port;
        }

        return UriComponentsBuilder.fromUriString(baseUrl).pathSegment("internal", "financial-simulations")
                .pathSegment(path).build().encode().toUri();
    }
}

package dev.bum.payment_gateway_service.service.gateway.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import dev.bum.common.service.paymentgateway.notification.*;
import dev.bum.common.service.ticket.payment.enums.*;
import org.junit.jupiter.api.*;
import dev.bum.payment_gateway_service.feign.FeignTestSupport;
import dev.bum.payment_gateway_service.feign.MerchantNotificationFeignClient;
import feign.Client;

import java.math.BigDecimal;
import java.net.*;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;

class StandardBankCancellationAdapterTest {
    final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    final AtomicReference<String> mode = new AtomicReference<>("OK");
    final AtomicReference<String> header = new AtomicReference<>();
    final AtomicReference<String> path = new AtomicReference<>();
    final AtomicReference<BankCancellationNotification> received = new AtomicReference<>();
    HttpServer server;
    URI url;
    StandardBankNotificationAdapter adapter;

    @BeforeEach
    void setup() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", exchange -> {
            var event = json.readValue(exchange.getRequestBody(), BankCancellationNotification.class);
            received.set(event);
            header.set(exchange.getRequestHeaders().getFirst("X-PG-Event-Type"));
            path.set(exchange.getRequestURI().getRawPath());
            var response = BankCancellationNotificationResponse.of(event);
            if (mode.get().equals("WRONG")) {
                response = BankCancellationNotificationResponse.builder()
                        .eventId("other-event")
                        .merchantId(response.merchantId())
                        .pgPaymentId(response.pgPaymentId())
                        .merchantPaymentNo(response.merchantPaymentNo())
                        .amount(response.amount())
                        .outcome(response.outcome())
                        .build();
            }
            byte[] body = mode.get().equals("EMPTY") ? new byte[0] : json.writeValueAsBytes(response);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(mode.get().equals("ACCEPTED") ? 202 : 200, body.length == 0 ? -1 : body.length);
            if (body.length != 0) exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        url = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/hook");
        adapter = new StandardBankNotificationAdapter(FeignTestSupport.client(
                MerchantNotificationFeignClient.class, new Client.Default(null, null)));
    }

    @Test
    void preservesTheRegisteredPathIncludingItsTrailingSlash() {
        URI registeredUrl = URI.create(url + "/v1/a%2Fb/");
        BankCancellationNotification notification = event("CANCELLED");

        assertThat(adapter.sendCancellation(registeredUrl, "registered-token", notification).matches(notification)).isTrue();
        assertThat(path.get()).isEqualTo(registeredUrl.getRawPath());
    }

    @AfterEach void stop() { server.stop(0); }

    @Test
    void sendsTheStandardHeaderAndAnExplicitDtoToTheRegisteredUrl() {
        var event = event("CANCELLED");
        assertThat(adapter.sendCancellation(url, "registered-token", event).matches(event)).isTrue();
        assertThat(received.get()).isEqualTo(event);
        assertThat(header.get()).isEqualTo(BankCancellationNotification.EVENT_TYPE);
    }

    @Test
    void businessRejectionIsAlsoAFinalAcknowledgement() {
        var event = event("REJECTED");
        assertThat(adapter.sendCancellation(url, "registered-token", event).outcome()).isEqualTo("REJECTED");
    }

    @Test
    void acceptedEmptyAndWrongEventResponsesAreNotDeliveryCompletion() {
        for (String response : new String[]{"ACCEPTED", "EMPTY", "WRONG"}) {
            mode.set(response);
            assertThatThrownBy(() -> adapter.sendCancellation(url, "registered-token", event("CANCELLED")))
                    .isInstanceOf(RuntimeException.class);
        }
    }

    BankCancellationNotification event(String outcome) {
        String id = "20261110550e8400-e29b-41d4-a716-446655440000";
        return BankCancellationNotification.builder()
                .version(1)
                .eventId(id + ":CANCEL:INITIAL")
                .merchantId(1L)
                .pgPaymentId(id)
                .merchantPaymentNo("PAY-1")
                .buyerReference("buyer")
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .amount(new BigDecimal("100"))
                .accountNumber("1111-123456")
                .bankCompany(BankCompany.KB)
                .outcome(outcome)
                .reason(outcome.equals("CANCELLED") ? "PG_MERCHANT_CANCELLED" : "ALREADY_DEPOSITED")
                .cancelledAt(outcome.equals("CANCELLED") ? LocalDateTime.of(2026, 11, 10, 15, 0) : null)
                .fundsReturned(false)
                .build();
    }
}

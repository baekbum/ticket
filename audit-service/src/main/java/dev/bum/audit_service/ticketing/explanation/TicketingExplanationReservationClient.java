package dev.bum.audit_service.ticketing.explanation;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.ticket.reservation.dto.ReservationCondRequest;
import dev.bum.common.service.ticket.reservation.dto.ReservationResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Supplier;

@Component
class TicketingExplanationReservationClient {

    private static final String MANAGE_RESERVATIONS = "/api/v1/manage/reservation";

    private final RestClient client;

    TicketingExplanationReservationClient(
            RestClient.Builder builder,
            @Value("${app.ticketing-explanation.ticket-url:http://localhost:8082}") String ticketUrl
    ) {

        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build());
        factory.setReadTimeout(Duration.ofSeconds(4));

        client = builder.baseUrl(ticketUrl)
                .requestFactory(factory)
                .build();
    }

    CustomPageResponse<ReservationResponse> search(ReservationCondRequest condition, String authorization) {

        return read(() -> client.post()
                .uri(MANAGE_RESERVATIONS + "/select")
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .body(condition)
                .retrieve()
                .body(new ParameterizedTypeReference<CustomPageResponse<ReservationResponse>>() {}));
    }

    ReservationResponse find(long reservationId, String authorization) {

        return read(() -> client.get()
                .uri(MANAGE_RESERVATIONS + "/select/id/{id}", reservationId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .retrieve()
                .body(ReservationResponse.class));
    }

    private <T> T read(Supplier<T> query) {

        try {
            T result = query.get();

            if (result == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "예매 조회 응답이 비어 있습니다.");
            }

            return result;
        } catch (RestClientResponseException failure) {
            if (failure.getStatusCode().value() == 401 || failure.getStatusCode().value() == 403) {
                throw new ResponseStatusException(failure.getStatusCode(), "예매 조회 권한을 확인해주세요.");
            }

            if (failure.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "예매 또는 공연 회차를 찾을 수 없습니다.");
            }

            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "예매 조회에 실패했습니다.");
        } catch (RestClientException failure) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "예매 서비스에 연결할 수 없습니다.");
        }
    }
}

package dev.bum.audit_service.ticketing.explanation.client;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.ticket.reservation.dto.CancelReservationRequest;
import dev.bum.common.service.ticket.reservation.dto.ReservationCondRequest;
import dev.bum.common.service.ticket.reservation.dto.ReservationDetailResponse;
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
public class TicketingExplanationReservationClient {

    private static final String MANAGE_RESERVATIONS = "/api/v1/manage/reservation";

    private final RestClient client;
    private final RestClient refundClient;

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

        JdkClientHttpRequestFactory refundFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build());
        refundFactory.setReadTimeout(Duration.ofSeconds(100));
        refundClient = builder.requestFactory(refundFactory).build();
    }

    public CustomPageResponse<ReservationResponse> search(ReservationCondRequest condition, String authorization) {

        return read(() -> client.post()
                .uri(MANAGE_RESERVATIONS + "/select")
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .body(condition)
                .retrieve()
                .body(new ParameterizedTypeReference<CustomPageResponse<ReservationResponse>>() {}));
    }

    public ReservationResponse find(long reservationId, String authorization) {

        return read(() -> client.get()
                .uri(MANAGE_RESERVATIONS + "/select/id/{id}", reservationId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .retrieve()
                .body(ReservationResponse.class));
    }

    public ReservationDetailResponse findDetail(long reservationId, String authorization) {

        return read(() -> client.get()
                .uri(MANAGE_RESERVATIONS + "/select/detail/{id}", reservationId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .retrieve()
                .body(ReservationDetailResponse.class));
    }

    public void cancel(long reservationId, CancelReservationRequest request, String authorization) {

        write(() -> client.put()
                .uri(MANAGE_RESERVATIONS + "/cancel/id/{id}", reservationId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .body(request)
                .retrieve()
                .toBodilessEntity());
    }

    public void refund(long reservationId, CancelReservationRequest request, String authorization) {

        write(() -> refundClient.post()
                .uri(MANAGE_RESERVATIONS + "/{id}/refunds", reservationId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .body(request)
                .retrieve()
                .toBodilessEntity());
    }

    private void write(Runnable command) {

        try {
            command.run();
        } catch (RestClientResponseException failure) {
            HttpStatus status = HttpStatus.resolve(failure.getStatusCode().value());

            if (status == HttpStatus.BAD_REQUEST) {
                throw new ResponseStatusException(status, "예매 상태, 환불 기한과 입력한 환불 정보를 확인해주세요.");
            }

            if (status == HttpStatus.CONFLICT) {
                throw new ResponseStatusException(status, "진행 중인 취소·환불이 있습니다. 예매 처리 내역을 확인해주세요.");
            }

            if (status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN) {
                throw new ResponseStatusException(status, "예매 취소·환불을 실행할 권한을 확인해주세요.");
            }

            throw unconfirmed();
        } catch (RestClientException failure) {
            throw unconfirmed();
        }
    }

    private ResponseStatusException unconfirmed() {

        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "예매 취소·환불 결과를 확인할 수 없습니다. 같은 제재를 다시 실행해 상태를 확인해주세요.");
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

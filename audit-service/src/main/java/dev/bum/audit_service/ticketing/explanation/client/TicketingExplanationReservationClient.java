package dev.bum.audit_service.ticketing.explanation.client;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.ticket.reservation.dto.CancelReservationRequest;
import dev.bum.common.service.ticket.reservation.dto.ReservationCondRequest;
import dev.bum.common.service.ticket.reservation.dto.ReservationDetailResponse;
import dev.bum.common.service.ticket.reservation.dto.ReservationResponse;
import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;
import feign.codec.EncodeException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.function.Supplier;

@Component
@RequiredArgsConstructor
public class TicketingExplanationReservationClient {

    private final TicketingExplanationReservationFeignClient client;

    public CustomPageResponse<ReservationResponse> search(ReservationCondRequest condition, String authorization) {

        return read(() -> client.search(condition, authorization));
    }

    public ReservationResponse find(long reservationId, String authorization) {

        return read(() -> client.find(reservationId, authorization));
    }

    public ReservationDetailResponse findDetail(long reservationId, String authorization) {

        return read(() -> client.findDetail(reservationId, authorization));
    }

    public void cancel(long reservationId, CancelReservationRequest request, String authorization) {

        write(() -> client.cancel(reservationId, request, authorization));
    }

    public void refund(long reservationId, CancelReservationRequest request, String authorization) {

        write(() -> client.refund(reservationId, request, authorization));
    }

    public void cancelWithDeferredRefund(long reservationId, long caseId, String userId, long eventId, String authorization) {
        write(() -> client.cancelWithDeferredRefund(reservationId, caseId, userId, eventId, authorization));
    }

    private void write(Runnable command) {

        try {
            command.run();
        } catch (FeignException failure) {
            HttpStatus status = HttpStatus.resolve(failure.status());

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
        } catch (RetryableException | DecodeException | EncodeException failure) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "예매 서비스에 연결할 수 없습니다.");
        } catch (FeignException failure) {
            if (failure.status() == 401 || failure.status() == 403) {
                throw new ResponseStatusException(HttpStatus.valueOf(failure.status()), "예매 조회 권한을 확인해주세요.");
            }

            if (failure.status() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "예매 또는 공연 회차를 찾을 수 없습니다.");
            }

            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "예매 조회에 실패했습니다.");
        }
    }
}

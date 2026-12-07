package dev.bum.ticket_service.controller.advice;

import com.fasterxml.jackson.annotation.JsonInclude;
import dev.bum.common.service.ticket.payment.dto.PaymentRefundProcessResponse;
import dev.bum.ticket_service.controller.reservation.reservation.ReservationRefundController;
import dev.bum.ticket_service.controller.reservation.reservation.ReservationRefundManagementController;
import dev.bum.ticket_service.exception.reservation.GatewayRefundRequestException;
import feign.FeignException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice(assignableTypes = {ReservationRefundController.class, ReservationRefundManagementController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayRefundExceptionHandler {

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<RefundErrorResponse> busy(PessimisticLockingFailureException failure) {

        return ResponseEntity.status(409).body(new RefundErrorResponse(
                "RESERVATION_PROCESSING", "해당 예매에 대한 처리가 진행 중입니다. 잠시 후 다시 시도해 주세요."));
    }

    @ExceptionHandler(GatewayRefundRequestException.class)
    public ResponseEntity<RefundErrorResponse> conflict(GatewayRefundRequestException failure) {

        return ResponseEntity.status(failure.getStatus()).body(new RefundErrorResponse(
                failure.getCode(), failure.getMessage(), failure.getApplication()));
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<RefundErrorResponse> unavailable(FeignException failure) {

        if (failure.status() == 400 || failure.status() == 409) {
            return ResponseEntity.status(409).body(new RefundErrorResponse(
                    "GATEWAY_REFUND_REJECTED", "환불 요청이 거절되었습니다. 신청 내용을 확인하거나 기존 신청을 철회해주세요."));
        }

        return ResponseEntity.status(503).body(new RefundErrorResponse(
                "GATEWAY_REFUND_UNCONFIRMED", "환불 결과를 확인하지 못했습니다. 같은 신청으로 다시 시도해주세요."));
    }

    private record RefundErrorResponse(
            String code,
            String message,
            @JsonInclude(JsonInclude.Include.NON_NULL) PaymentRefundProcessResponse application
    ) {
        private RefundErrorResponse(String code, String message) {
            this(code, message, null);
        }
    }
}

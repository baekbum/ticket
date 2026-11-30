package dev.bum.audit_service.ticketing.explanation.dto;

import dev.bum.common.service.ticket.payment.dto.RefundAccountRequest;
import dev.bum.common.service.ticket.reservation.enums.ReservationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;
import java.time.LocalDate;

public final class TicketingExplanationSanction {

    private TicketingExplanationSanction() {
    }

    public record CancelReservation(
            // 관리자가 확인한 예매 ID.
            @NotNull @Positive Long reservationId,

            // 결제 완료된 무통장 예매에 전달할 환불 계좌.
            @Valid RefundAccountRequest refundAccount
    ) {
    }

    public record SuspendAccount(
            // 계정 정지 종료일. null이면 무기한이다.
            LocalDate suspendUntil
    ) {
    }

    public record Preview(
            // 제재 대상으로 선택된 예매 ID.
            long reservationId,

            // 실행 직전에 확인한 예매 상태.
            ReservationStatus reservationStatus,

            // 무통장 환불 계좌 입력 여부.
            boolean refundAccountRequired
    ) {
    }

    public record Result(
            // 제재 대상으로 확정된 예매 ID.
            long reservationId,

            // 취소를 요청한 관리자 ID.
            String cancellationRequestedBy,

            // 예매 취소 요청이 저장된 시각.
            Instant cancellationRequestedAt,

            // 전체 예매 취소 확인 시각.
            Instant cancellationCompletedAt,

            // 취소·환불을 완료하지 못한 이유.
            String cancellationFailure,

            // 요청한 계정 정지 종료일.
            LocalDate suspendUntil,

            // 계정 정지를 요청한 관리자 ID.
            String suspensionRequestedBy,

            // 계정 정지 요청이 저장된 시각.
            Instant suspensionRequestedAt,

            // 계정 정지 확인 시각.
            Instant suspensionCompletedAt,

            // 계정 정지를 완료하지 못한 이유.
            String suspensionFailure
    ) {
    }
}

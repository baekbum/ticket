package dev.bum.ticket_service.controller.reservation.reservation;

import dev.bum.common.service.ticket.reservation.dto.CancelReservationRequest;
import dev.bum.ticket_service.service.payment.refund.RefundActionResponse;
import dev.bum.ticket_service.service.payment.refund.ReservationRefundService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/manage/reservation/{reservationId}/refunds")
public class ReservationRefundManagementController {

    private final ReservationRefundService refunds;

    @PostMapping
    public RefundActionResponse refund(
            @PathVariable long reservationId,
            @Valid @RequestBody CancelReservationRequest request
    ) {

        return refunds.request(request.getUserId(), reservationId, request);
    }
}

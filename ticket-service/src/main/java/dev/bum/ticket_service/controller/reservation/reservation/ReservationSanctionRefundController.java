package dev.bum.ticket_service.controller.reservation.reservation;

import dev.bum.common.service.ticket.payment.dto.RefundAccountRequest;
import dev.bum.common.service.ticket.payment.dto.SanctionRefundView;
import dev.bum.ticket_service.service.payment.refund.ReservationRefundCommandService;
import feign.FeignException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ReservationSanctionRefundController {

    private static final String ADMIN = "/api/v1/manage/reservation/{reservationId}/sanction-refunds/{caseId}";
    private static final String OWNER = "/api/v1/reservation/{reservationId}/sanction-refunds/{caseId}";

    private final ReservationRefundCommandService refunds;

    @PutMapping(ADMIN)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable long reservationId, @PathVariable long caseId,
                       @RequestParam String userId, @RequestParam long eventId) {
        refunds.cancelSanctionedBankReservation(userId, eventId, reservationId, caseId);
    }

    @GetMapping(ADMIN)
    public SanctionRefundView status(@PathVariable long reservationId, @PathVariable long caseId) {
        return refunds.findSanction(reservationId, caseId, null);
    }

    @PostMapping(ADMIN + "/execute")
    public SanctionRefundView execute(@PathVariable long reservationId, @PathVariable long caseId) {
        refunds.prepareSanctionExecution(reservationId, caseId);
        try {
            return refunds.executeSanction(reservationId, caseId);
        } catch (FeignException failure) {
            if (failure.status() == 400) {
                return refunds.recordSanctionRejection(reservationId, caseId);
            }
            return refunds.findSanction(reservationId, caseId, null);
        }
    }

    @GetMapping(OWNER)
    public SanctionRefundView statusMine(@PathVariable long reservationId, @PathVariable long caseId,
                                         @AuthenticationPrincipal String userId) {
        if (userId == null || userId.isBlank()) {
            throw new AccessDeniedException("로그인이 필요합니다.");
        }
        if (userId == null || userId.isBlank()) {
            throw new AccessDeniedException("로그인이 필요합니다.");
        }
        if (userId == null || userId.isBlank()) {
            throw new AccessDeniedException("로그인이 필요합니다.");
        }
        return refunds.findSanction(reservationId, caseId, userId);
    }

    @PutMapping(OWNER + "/account")
    public SanctionRefundView account(@PathVariable long reservationId, @PathVariable long caseId,
                                      @AuthenticationPrincipal String userId,
                                      @Valid @RequestBody RefundAccountRequest account) {
        return refunds.submitSanctionAccount(userId, reservationId, caseId, account);
    }
}

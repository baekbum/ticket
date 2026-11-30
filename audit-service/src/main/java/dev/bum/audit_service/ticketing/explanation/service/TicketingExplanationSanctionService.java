package dev.bum.audit_service.ticketing.explanation.service;

import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogEntity;
import dev.bum.audit_service.ticketing.explanation.client.TicketingExplanationReservationClient;
import dev.bum.audit_service.ticketing.explanation.client.TicketingExplanationUserClient;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationRepository;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationSanctionEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationSanctionRepository;
import dev.bum.common.service.ticket.payment.dto.RefundAccountRequest;
import dev.bum.common.service.ticket.payment.enums.PaymentMethod;
import dev.bum.common.service.ticket.reservation.dto.CancelReservationRequest;
import dev.bum.common.service.ticket.reservation.dto.ReservationDetailResponse;
import dev.bum.common.service.ticket.reservation.dto.ReservationResponse;
import dev.bum.common.service.ticket.reservation.enums.ReservationStatus;
import dev.bum.common.service.ticket.ticket.dto.TicketResponse;
import dev.bum.common.service.ticket.ticket.enums.TicketStatus;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Status.VIOLATION_CONFIRMED;
import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanationSanction.*;

@Service
public class TicketingExplanationSanctionService {

    // 계정 정지 종료일 판단에 사용하는 서비스 시간대.
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    // 제재의 근거 및 선택된 예매를 확인한다.
    private final TicketingExplanationRepository cases;
    // 실행 요청과 완료 단계를 조회하고 저장한다.
    private final TicketingExplanationSanctionRepository sanctions;
    // 예매 조회, 취소, 환불을 호출한다.
    private final TicketingExplanationReservationClient reservations;
    // 계정 정지를 호출한다.
    private final TicketingExplanationUserClient users;
    // 취소 확인과 계정 정지를 각각 커밋한다.
    private final TransactionTemplate transactions;

    /**
     * 제재 및 외부 처리 단계의 의존성을 주입한다.
     */
    TicketingExplanationSanctionService(
            TicketingExplanationRepository cases,
            TicketingExplanationSanctionRepository sanctions,
            TicketingExplanationReservationClient reservations,
            TicketingExplanationUserClient users,
            PlatformTransactionManager transactionManager
    ) {

        this.cases = cases;
        this.sanctions = sanctions;
        this.reservations = reservations;
        this.users = users;
        transactions = new TransactionTemplate(transactionManager);
    }

    /**
     * 현재 예매 상태와 환불 계좌 입력 여부를 확인한다.
     */
    public Preview preview(long id, String authorization) {

        TicketingExplanationEntity explanation = cases.findById(id).orElseThrow(this::notFound);
        long reservationId = selectedReservation(explanation);
        ReservationDetailResponse detail = reservation(explanation, reservationId, authorization);
        ReservationStatus status = status(detail);

        return new Preview(reservationId, status, requiresRefundAccount(detail, status));
    }

    /**
     * 선택한 예매의 취소 또는 환불을 실행하고 결과를 기록한다.
     */
    public Result cancelReservation(long id, String actor, CancelReservation request, String authorization) {

        transactions.executeWithoutResult(ignored -> prepareCancellation(id, actor, request.reservationId()));

        return withLockedSanction(id, sanction -> {
            try {
                cancel(sanction, request.refundAccount(), authorization);
            } catch (ResponseStatusException failure) {
                sanction.recordCancellationFailure(failure.getReason());
            }
        });
    }

    /**
     * 예매 취소를 확인한 뒤 관리자가 별도로 요청한 정지를 실행한다.
     */
    public Result suspendAccount(long id, String actor, SuspendAccount request, String authorization) {

        withLockedSanction(id, sanction -> prepareSuspension(sanction, actor, request.suspendUntil()));

        return withLockedSanction(id, sanction -> {
            try {
                suspend(sanction, authorization);
            } catch (ResponseStatusException failure) {
                sanction.recordSuspensionFailure(failure.getReason());
            }
        });
    }

    /**
     * 최신 취소 대상 예매를 확인하고 취소 요청 정보를 남긴다.
     */
    private void prepareCancellation(long id, String actor, long reservationId) {

        TicketingExplanationEntity explanation = cases.findLockedById(id).orElseThrow(this::notFound);

        if (selectedReservation(explanation) != reservationId) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "취소 대상으로 지정된 예매가 변경되었습니다. 다시 조회해주세요.");
        }

        if (!sanctions.existsById(id)) {
            sanctions.save(new TicketingExplanationSanctionEntity(explanation, reservationId, actor));
        }
    }

    /**
     * 계정 정지는 전체 취소 이후에만 접수하고, 재시도에는 최초 종료일을 적용한다.
     */
    private void prepareSuspension(TicketingExplanationSanctionEntity sanction, String actor, LocalDate until) {

        if (sanction.getCancellationCompletedAt() == null) {
            throw cancellationRequired();
        }

        if (sanction.getSuspensionCompletedAt() != null) {
            return;
        }

        if (sanction.getSuspensionRequestedAt() != null) {
            if (!Objects.equals(sanction.getSuspendUntil(), until)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "계정 정지 요청이 이미 접수되었습니다. 기존 종료일로 다시 시도해주세요.");
            }

            return;
        }

        if (until != null && until.isBefore(LocalDate.now(SEOUL))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "계정 정지 종료일을 확인해주세요.");
        }

        sanction.requestSuspension(actor, until);
    }

    /**
     * 동시에 들어온 제재 요청을 막고 단계별 결과를 저장한다.
     */
    private Result withLockedSanction(long id, Consumer<TicketingExplanationSanctionEntity> step) {

        try {
            return transactions.execute(ignored -> {
                TicketingExplanationSanctionEntity sanction = sanctions.findLockedByCaseId(id).orElseThrow(this::cancellationRequired);
                step.accept(sanction);

                return sanction.toResult();
            });
        } catch (PessimisticLockingFailureException failure) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "다른 관리자가 제재를 실행 중입니다. 잠시 후 다시 조회해주세요.");
        }
    }

    /**
     * 입금 대기 건을 취소하거나 결제된 잔여 티켓을 환불하고 전체 취소 상태를 확인한다.
     */
    private void cancel(TicketingExplanationSanctionEntity sanction, RefundAccountRequest account, String authorization) {

        if (sanction.getCancellationCompletedAt() != null) {
            return;
        }

        long id = sanction.getReservationId();
        ReservationDetailResponse detail = reservation(sanction.getExplanation(), id, authorization);
        ReservationStatus current = status(detail);

        if (current == ReservationStatus.CANCELLED) {
            sanction.cancellationCompleted();
            return;
        }

        if (current == ReservationStatus.EXPIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "만료된 예매는 취소·환불할 수 없습니다.");
        }

        boolean pendingPayment = current == ReservationStatus.PENDING_PAYMENT;
        boolean accountRequired = requiresRefundAccount(detail, current);

        if (accountRequired && account == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "무통장 환불에 사용할 계좌를 입력해주세요.");
        }

        String ticketStatus = pendingPayment ? TicketStatus.PENDING_PAYMENT.name() : TicketStatus.PAID.name();
        List<Long> ticketIds = detail.getTickets().stream()
                .filter(ticket -> ticketStatus.equals(ticket.getStatus()))
                .map(TicketResponse::getTicketId)
                .toList();

        if (ticketIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "취소할 수 있는 티켓을 확인할 수 없습니다.");
        }

        CancelReservationRequest request = CancelReservationRequest.builder()
                .userId(detail.getReservation().getUserId())
                .eventId(detail.getReservation().getEventId())
                .selectedTicketIdList(ticketIds)
                .refundAccount(accountRequired ? account : null)
                .build();

        if (pendingPayment) {
            reservations.cancel(id, request, authorization);
        } else {
            reservations.refund(id, request, authorization);
        }

        ReservationResponse updated = reservations.find(id, authorization);

        if (!matches(sanction.getExplanation().getDetectionLog(), id, updated)
                || !ReservationStatus.CANCELLED.name().equals(updated.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "예매 전체 취소가 확인되지 않았습니다. 예매 상태를 다시 확인해주세요.");
        }

        sanction.cancellationCompleted();
    }

    /**
     * 예매 취소가 완료된 뒤 확정된 사용자에게 계정 정지를 적용한다.
     */
    private void suspend(TicketingExplanationSanctionEntity sanction, String authorization) {

        if (sanction.getSuspensionCompletedAt() != null) {
            return;
        }

        if (sanction.getSuspendUntil() != null && sanction.getSuspendUntil().isBefore(LocalDate.now(SEOUL))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "지정한 정지 종료일이 지났습니다. 회원 관리에서 계정 상태를 확인해주세요.");
        }

        users.suspend(sanction.getExplanation().getDetectionLog().getUserId(), sanction.getSuspendUntil(), authorization);
        sanction.suspensionCompleted();
    }

    /**
     * 서버에 저장된 반려 건의 취소 대상 예매 ID를 가져온다.
     */
    private long selectedReservation(TicketingExplanationEntity explanation) {

        if (explanation.getStatus() != VIOLATION_CONFIRMED || explanation.getCancellationReservationId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "반려된 소명 건에서 취소 대상 예매를 먼저 지정해주세요.");
        }

        return explanation.getCancellationReservationId();
    }

    /**
     * 조회된 예매의 사용자와 공연 회차가 소명 건에 속하는지 확인한다.
     */
    private ReservationDetailResponse reservation(TicketingExplanationEntity explanation, long id, String authorization) {

        TicketingDetectionLogEntity detection = explanation.getDetectionLog();
        ReservationDetailResponse detail = reservations.findDetail(id, authorization);
        if (!matches(detection, id, detail.getReservation())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "선택한 예매의 사용자 또는 공연 회차가 소명 건과 일치하지 않습니다.");
        }

        if (detail.getTickets() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "예매의 티켓 정보를 확인할 수 없습니다.");
        }

        return detail;
    }

    /**
     * 예매 조회 결과의 ID, 사용자, 회차를 확인한다.
     */
    private boolean matches(TicketingDetectionLogEntity detection, long id, ReservationResponse reservation) {

        return reservation != null && reservation.getReservationId() == id && reservation.getEventId() == detection.getEventId()
                && detection.getUserId().equals(reservation.getUserId());
    }

    /**
     * 예매 서비스의 응답에서 지원하는 예매 상태를 가져온다.
     */
    private ReservationStatus status(ReservationDetailResponse detail) {

        for (ReservationStatus status : ReservationStatus.values()) {
            if (status.name().equals(detail.getReservation().getStatus())) {
                return status;
            }
        }

        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "예매 상태를 확인할 수 없습니다.");
    }

    /**
     * 결제된 무통장 예매에만 환불 계좌 입력을 요청한다.
     */
    private boolean requiresRefundAccount(ReservationDetailResponse detail, ReservationStatus status) {

        return (status == ReservationStatus.PAID || status == ReservationStatus.PARTIALLY_CANCELLED)
                && detail.getPayment() != null && detail.getPayment().getMethod() == PaymentMethod.BANK_TRANSFER;
    }

    /**
     * 소명 건을 찾을 수 없을 때 관리자 응답을 구성한다.
     */
    private ResponseStatusException notFound() {

        return new ResponseStatusException(HttpStatus.NOT_FOUND, "소명 건을 찾을 수 없습니다.");
    }

    /**
     * 계정 정지 요청에서 예매 취소가 선행되어야 함을 안내한다.
     */
    private ResponseStatusException cancellationRequired() {

        return new ResponseStatusException(HttpStatus.CONFLICT, "예매 취소를 완료한 뒤 계정을 정지할 수 있습니다.");
    }
}

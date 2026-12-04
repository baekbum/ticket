package dev.bum.ticket_service.service.payment.refund;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.paymentgateway.refund.GatewayPaymentRefundRequest;
import dev.bum.common.service.paymentgateway.refund.PaymentRefundResult;
import dev.bum.common.service.ticket.coupon.coupon.enums.UserCouponStatus;
import dev.bum.common.service.ticket.payment.dto.PaymentRefundProcessCondRequest;
import dev.bum.common.service.ticket.payment.dto.PaymentRefundProcessResponse;
import dev.bum.common.service.ticket.payment.enums.PaymentStatus;
import dev.bum.common.service.ticket.reservation.enums.ReservationStatus;
import dev.bum.common.service.ticket.ticket.enums.TicketStatus;
import dev.bum.ticket_service.audit.AuditDataMapper;
import dev.bum.ticket_service.audit.AuditLog;
import dev.bum.ticket_service.exception.reservation.ReservationCancellationInProgressException;
import dev.bum.ticket_service.jpa.payment.payment.Payment;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundHistory;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundHistoryJpaRepository;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundHistoryType;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundProcess;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundProcessJpaRepository;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundProcessStatus;
import dev.bum.ticket_service.jpa.reservation.reservation.Reservation;
import dev.bum.ticket_service.jpa.coupon.userCoupon.UserCouponRepository;
import dev.bum.ticket_service.jpa.reservation.reservation.ReservationJpaRepository;
import dev.bum.ticket_service.jpa.reservation.reservationDiscount.ReservationDiscount;
import dev.bum.ticket_service.jpa.reservation.reservationDiscount.ReservationDiscountJpaRepository;
import dev.bum.ticket_service.jpa.seat.Seat;
import dev.bum.ticket_service.jpa.ticket.Ticket;
import dev.bum.ticket_service.jpa.ticket.TicketJpaRepository;
import dev.bum.ticket_service.service.reservation.reservation.CancellationTicketValidator;
import dev.bum.ticket_service.service.seat.SeatCacheService;
import dev.bum.ticket_service.service.ticket.TicketPurchaseCountService;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentRefundProcessService {

    // 결제 환불 결과와 실패 이력을 기록하는 도구.
    private final PaymentRefundRollbackRecorder paymentRefundRollbackRecorder;
    // 결제 환불 처리 데이터를 조회하고 저장하는 레포지토리.
    private final PaymentRefundProcessJpaRepository paymentRefundProcessJpaRepository;
    // 결제 환불 이력 데이터를 조회하고 저장하는 레포지토리.
    private final PaymentRefundHistoryJpaRepository paymentRefundHistoryJpaRepository;
    // 예매 데이터를 조회하고 저장하는 레포지토리.
    private final ReservationJpaRepository reservationJpaRepository;
    // 티켓 데이터를 조회하고 저장하는 레포지토리.
    private final TicketJpaRepository ticketJpaRepository;
    // 예매 할인 데이터를 조회하고 저장하는 레포지토리.
    private final ReservationDiscountJpaRepository reservationDiscountJpaRepository;
    // 사용자 쿠폰 데이터를 조회하고 저장하는 레포지토리.
    private final UserCouponRepository userCouponRepository;
    // 좌석 캐시 업무 처리를 담당하는 서비스.
    private final SeatCacheService seatCacheService;
    // 티켓 구매 수량 업무 처리를 담당하는 서비스.
    private final TicketPurchaseCountService ticketPurchaseCountService;
    private final RefundAccountCipher refundAccountCipher;

    @Value("${app.payment-gateway.merchant-id:1}")
    private long merchantId;

    /**
     * 검색 조건에 맞는 결제 환불 처리 정보를 조회한다.
     */
    @Transactional(readOnly = true)
    public CustomPageResponse<PaymentRefundProcessResponse> selectByCond(
            PaymentRefundProcessCondRequest cond
    ) {

        PaymentRefundProcessCondRequest normalizedCond =
                cond != null ? cond : PaymentRefundProcessCondRequest.builder().build();
        PageRequest pageable = PageRequest.of(
                normalizedCond.getPage() != null ? normalizedCond.getPage() : 0,
                normalizedCond.getSize() != null ? normalizedCond.getSize() : 10,
                makeSort(normalizedCond.getSort())
        );

        Page<PaymentRefundProcessResponse> page = paymentRefundProcessJpaRepository
                .findAll(makeSpec(normalizedCond), pageable)
                .map(PaymentRefundProcess::toResponse);

        return CustomPageResponse.of(
                page.getContent(),
                page.getSize(),
                page.getNumber(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    // 입금 전 취소가 진행 중인 환불 신청을 덮어쓰지 않도록 읽기만 한다.
    @Transactional(readOnly = true)
    public boolean hasUnfinishedRequest(Payment payment) {

        return paymentRefundProcessJpaRepository.findFirstByRefundPaymentReservationAndStatusInOrderByPaymentRefundProcessIdDesc(
                payment.getReservation(), List.of(PaymentRefundProcessStatus.REQUESTED,
                        PaymentRefundProcessStatus.GATEWAY_FAILED, PaymentRefundProcessStatus.GATEWAY_SUCCEEDED,
                        PaymentRefundProcessStatus.LOCAL_FAILED, PaymentRefundProcessStatus.WITHDRAW_REQUESTED)).isPresent();
    }

    /**
     * 결제 환불 처리 처리에서 로컬 처리 결과를 완료 상태로 반영한다.
     */
    @AuditLog(
            action = "PAYMENT_REFUND_PROCESS_LOCAL_COMPLETE",
            targetType = "PAYMENT_REFUND_PROCESS")
    @Transactional
    public PaymentRefundProcessResponse completeLocal(Long paymentRefundProcessId) {
        PaymentRefundProcess process = lockProcess(paymentRefundProcessId);
        trackRollback(process);

        if (process.getStatus() != PaymentRefundProcessStatus.GATEWAY_SUCCEEDED
                && process.getStatus() != PaymentRefundProcessStatus.LOCAL_FAILED) {
            throw new IllegalArgumentException(
                    "gateway 환불 성공 이후 로컬 반영이 완료되지 않은 환불 처리만 수동 완료 처리할 수 있습니다.");
        }

        PaymentRefundProcessStatus beforeStatus = process.getStatus();
        completeLocal(process, true);
        AuditDataMapper.setFieldChange("status", beforeStatus, process.getStatus());
        return process.toResponse();
    }

    @Transactional(readOnly = true)
    public GatewayCheckTarget gatewayCheckTarget(Long processId) {
        PaymentRefundProcess process = findProcess(processId);
        requireReconciliationStatus(process.getStatus());
        return GatewayCheckTarget.builder()
                .pgPaymentId(process.getPayment().getPgPaymentId())
                .alreadyApplied(process.getStatus() == PaymentRefundProcessStatus.LOCAL_SUCCEEDED)
                .zeroRefund(process.getRefundAmount() == 0)
                .build();
    }

    @Builder
    public record GatewayCheckTarget(String pgPaymentId, boolean alreadyApplied, boolean zeroRefund) {}

    @AuditLog(action = "PAYMENT_REFUND_PROCESS_GATEWAY_RECONCILE", targetType = "PAYMENT_REFUND_PROCESS")
    @Transactional
    public void applyVerifiedGatewayRefund(Long processId, PaymentRefundResult result) {
        PaymentRefundProcess process = lockProcess(processId);
        PaymentRefundProcessStatus beforeStatus = process.getStatus();
        requireReconciliationStatus(beforeStatus);
        if (beforeStatus == PaymentRefundProcessStatus.LOCAL_SUCCEEDED) return;

        if (process.getRefundAmount() == 0) {
            if (result != null || beforeStatus == PaymentRefundProcessStatus.GATEWAY_FAILED) {
                throw new IllegalArgumentException("금융 요청 없이 완료 가능한 환불인지 확인할 수 없습니다.");
            }
        } else {
            GatewayPaymentRefundRequest request = RefundGatewayRequestFactory.from(process, merchantId, refundAccountCipher);
            String paymentId = process.getPayment().getPgPaymentId();
            String requestId = processId.toString();
            boolean matches = result != null && "SUCCEEDED".equals(result.outcome())
                    && switch (process.getPayment().getMethod()) {
                        case CREDIT_CARD -> result.matches(request.toCard(paymentId, requestId));
                        case BANK_TRANSFER -> result.matches(request.toBank(paymentId, requestId));
                        default -> false;
                    };
            if (!matches) throw new IllegalArgumentException("PG 환불 성공 결과가 원래 신청과 일치하지 않습니다.");
        }

        trackRollback(process);
        if (beforeStatus == PaymentRefundProcessStatus.GATEWAY_FAILED) process.gatewaySucceeded();
        completeLocal(process, true);
        AuditDataMapper.setFieldChange("status", beforeStatus, process.getStatus());
    }

    private void requireReconciliationStatus(PaymentRefundProcessStatus status) {
        if (status != PaymentRefundProcessStatus.GATEWAY_FAILED
                && status != PaymentRefundProcessStatus.GATEWAY_SUCCEEDED
                && status != PaymentRefundProcessStatus.LOCAL_FAILED
                && status != PaymentRefundProcessStatus.LOCAL_SUCCEEDED) {
            throw new IllegalArgumentException("PG 결과 확인이 필요한 환불 상태가 아닙니다.");
        }
    }

    private PaymentRefundProcess lockProcess(Long paymentRefundProcessId) {
        Long reservationId = paymentRefundProcessJpaRepository.findReservationIdById(paymentRefundProcessId)
                .orElseThrow(() -> new IllegalArgumentException("환불 처리 현황을 찾을 수 없습니다."));

        // 프로세스나 티켓을 읽기 전에 사용자·관리자 취소와 같은 예매 행을 잠근다.
        try {
            reservationJpaRepository.findByIdForUpdateNowait(reservationId)
                    .orElseThrow(() -> new IllegalArgumentException("예매 정보를 찾을 수 없습니다."));
        } catch (PessimisticLockingFailureException e) {
            throw new ReservationCancellationInProgressException(e);
        }

        return findProcess(paymentRefundProcessId);
    }

    private PaymentRefundProcess findProcess(Long processId) {
        return paymentRefundProcessJpaRepository.findById(processId)
                .orElseThrow(() -> new IllegalArgumentException("환불 처리 현황을 찾을 수 없습니다."));
    }

    /**
     * 트랜잭션 롤백 시 실패 정보를 기록하도록 등록한다.
     */
    private void trackRollback(PaymentRefundProcess process) {

        // 트랜잭션 동기화가 활성화된 경우에만 롤백 후 기록을 예약한다.
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;

        // 같은 트랜잭션에서 동일 프로세스의 후처리를 중복 등록하지 않는다.
        boolean registered = TransactionSynchronizationManager.getSynchronizations().stream()
                .anyMatch(sync -> sync instanceof RefundRollbackSynchronization existing
                        && Objects.equals(existing.process.getPaymentRefundProcessId(), process.getPaymentRefundProcessId()));

        if (!registered) {
            TransactionSynchronizationManager.registerSynchronization(new RefundRollbackSynchronization(process));
        }
    }

    /**
     * 예외에서 기록할 오류 메시지를 추출한다.
     */
    private String messageOf(Throwable throwable) {

        if (throwable == null) {
            return null;
        }
        return throwable.getMessage() != null
                ? throwable.getMessage()
                : throwable.getClass().getSimpleName();
    }

    /**
     * 결제 환불 처리 처리에서 로컬 처리 결과를 완료 상태로 반영한다.
     */
    private void completeLocal(PaymentRefundProcess process, boolean applyPaymentRefund) {

        try {
            Payment payment = process.getPayment();
            Reservation reservation = process.getReservation();
            if (process.getSanctionCaseId() != null) {
                if (reservation.getStatus() != ReservationStatus.CANCELLED) {
                    throw new IllegalStateException("제재 예매 취소가 확인되지 않았습니다.");
                }

                if (applyPaymentRefund) {
                    applyPaymentRefund(payment, process);
                }
                savePaymentRefundHistory(process, payment);
                process.localSucceeded();
                return;
            }
            List<Ticket> selectedTickets = selectProcessTickets(process, reservation);
            CancellationTicketValidator.validate(reservation, selectedTickets);

            if (selectedTickets.isEmpty()
                    || selectedTickets.stream().anyMatch(ticket -> ticket.getStatus() != TicketStatus.PAID)) {
                throw new IllegalArgumentException("결제 완료 상태인 티켓만 환불 완료 처리할 수 있습니다.");
            }

            if (applyPaymentRefund) {
                applyPaymentRefund(payment, process);
            }

            boolean restoreCouponOnCancel = process.isFullCancellation()
                    && (reservation.getStatus() == ReservationStatus.PAID
                    || reservation.getStatus() == ReservationStatus.PARTIALLY_CANCELLED);

            ticketPurchaseCountService.release(reservation, selectedTickets);
            List<Seat> cancelledSeats = cancelTickets(selectedTickets);
            applyReservationCancelStatus(
                    reservation, process.isFullCancellation(), restoreCouponOnCancel);
            if (!process.isFullCancellation() && process.getRefund().getSnapshot().isRestoreCoupon()) {
                restoreUsedCoupons(reservation);
            }

            savePaymentRefundHistory(process, payment);

            process.localSucceeded();

            seatCacheService.syncAvailableSeatsAfterCommit(cancelledSeats, reservation.getUserId(), reservation.getOrderId());
        } catch (RuntimeException e) {
            process.localFailed(messageOf(e));
            throw e;
        }
    }

    /**
     * 결제 환불 처리 처리에서 환불 결과를 결제 정보에 반영한다.
     */
    private void applyPaymentRefund(Payment payment, PaymentRefundProcess process) {

        if (process.getRefundAmount() == 0 && process.getCancellationFeeAmount() == 0) return;

        if (payment.getStatus() == PaymentStatus.REFUNDED) {
            return;
        }

        if (payment.getStatus() == PaymentStatus.PAID
                || payment.getStatus() == PaymentStatus.PARTIALLY_REFUNDED) {
            payment.applyCancellation(
                    process.getRefundAmount(), process.getCancellationFeeAmount(),
                    process.getRefund().getSnapshot().getReservationFeeRefundAmount());
        }
    }

    /**
     * 결제 환불 결과를 이력으로 저장한다.
     */
    private void savePaymentRefundHistory(
            PaymentRefundProcess process,
            Payment payment
    ) {

        if (paymentRefundHistoryJpaRepository.existsByPaymentRefundProcessAndEventType(process,
                PaymentRefundHistoryType.LOCAL_APPLIED)) {
            throw new IllegalStateException("이미 환불 이력이 저장된 환불 처리입니다.");
        }

        paymentRefundHistoryJpaRepository.save(PaymentRefundHistory.create(process, payment));
    }

    /**
     * 환불 처리에 포함된 티켓을 조회한다.
     */
    private List<Ticket> selectProcessTickets(
            PaymentRefundProcess process,
            Reservation reservation
    ) {

        List<Long> ticketIds = parseTicketIds(process.getSelectedTicketIds());
        List<Ticket> tickets = ticketJpaRepository.findAllByTicketIdIn(ticketIds);
        if (tickets.size() != ticketIds.size()) {
            throw new IllegalArgumentException("환불 처리 대상 티켓을 찾을 수 없습니다.");
        }

        if (tickets.stream()
                .anyMatch(
                        ticket ->
                                !ticket.getReservation()
                                        .getReservationId()
                                        .equals(reservation.getReservationId()))) {
            throw new IllegalArgumentException("환불 처리 대상 티켓이 예매 정보와 일치하지 않습니다.");
        }
        return tickets;
    }

    /**
     * 저장된 값을 티켓 식별자 목록으로 변환한다.
     */
    private List<Long> parseTicketIds(String selectedTicketIds) {

        if (!StringUtils.hasText(selectedTicketIds)) {
            return List.of();
        }
        return Arrays.stream(selectedTicketIds.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(Long::valueOf)
                .toList();
    }

    /**
     * 결제 환불 처리 처리에서 처리 대상 티켓을 취소한다.
     */
    private List<Seat> cancelTickets(List<Ticket> selectedTickets) {

        selectedTickets.forEach(
                ticket -> {
                    if (ticket.getStatus() != TicketStatus.CANCELLED) {
                        ticket.cancel();
                    }

                    if (ticket.getSeat() != null) {
                        ticket.getSeat().available();
                    }
                });

        return selectedTickets.stream()
                .map(Ticket::getSeat)
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * 취소된 티켓 범위에 맞춰 예매 취소 상태를 반영한다.
     */
    private void applyReservationCancelStatus(
            Reservation reservation,
            boolean fullCancellation,
            boolean restoreCouponOnCancel
    ) {

        if (!fullCancellation) {
            reservation.partial_cancel();
            return;
        }

        reservation.cancel();
        if (restoreCouponOnCancel) {
            restoreUsedCoupons(reservation);
        }
    }

    /**
     * 취소한 예매에 사용된 쿠폰을 복원한다.
     */
    private void restoreUsedCoupons(Reservation reservation) {

        List<ReservationDiscount> discounts = reservationDiscountJpaRepository.findByReservation(reservation);

        for (ReservationDiscount discount : discounts) {
            if (discount.getUserCoupon() == null) continue;

            userCouponRepository.lockForUpdate(discount.getUserCoupon());
            if (discount.getUserCoupon().getStatus() == UserCouponStatus.USED) {
                discount.getUserCoupon().restore(LocalDateTime.now());
            }
        }
    }

    /**
     * 검색 조건을 JPA 조회 조건으로 구성한다.
     */
    private Specification<PaymentRefundProcess> makeSpec(PaymentRefundProcessCondRequest cond) {

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                root.fetch("refund", JoinType.LEFT)
                        .fetch("payment", JoinType.LEFT)
                        .fetch("reservation", JoinType.LEFT);
            }

            if (cond.getPaymentRefundProcessId() != null && cond.getPaymentRefundProcessId() > 0) {
                predicates.add(
                        cb.equal(
                                root.get("paymentRefundProcessId"),
                                cond.getPaymentRefundProcessId()));
            }

            if (cond.getReservationId() != null && cond.getReservationId() > 0) {
                predicates.add(
                        cb.equal(
                                root.get("refund")
                                        .get("payment")
                                        .get("reservation")
                                        .get("reservationId"),
                                cond.getReservationId()));
            }

            if (cond.getPaymentId() != null && cond.getPaymentId() > 0) {
                predicates.add(
                        cb.equal(
                                root.get("refund").get("payment").get("paymentId"),
                                cond.getPaymentId()));
            }

            if (StringUtils.hasText(cond.getPaymentNo())) {
                predicates.add(
                        cb.like(
                                root.get("refund").get("payment").get("paymentNo"),
                                "%" + cond.getPaymentNo() + "%"));
            }

            if (cond.getMethod() != null) {
                predicates.add(
                        cb.equal(
                                root.get("refund").get("payment").get("method"), cond.getMethod()));
            }

            if (StringUtils.hasText(cond.getStatus())) {
                predicates.add(
                        cb.equal(
                                root.get("status"),
                                PaymentRefundProcessStatus.valueOf(cond.getStatus())));
            } else if (cond.getStatuses() != null && !cond.getStatuses().isEmpty()) {
                predicates.add(root.get("status").in(cond.getStatuses().stream()
                        .map(PaymentRefundProcessStatus::valueOf)
                        .toList()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 요청한 정렬 조건을 구성한다.
     */
    private Sort makeSort(List<String> sorts) {

        if (sorts == null || sorts.isEmpty()) {
            return Sort.by(Sort.Direction.DESC, "paymentRefundProcessId");
        }

        List<Sort.Order> orders = new ArrayList<>();
        for (String sort : sorts) {
            String[] parts = sort.split("-");
            if (parts.length == 2) {
                String property =
                        switch (parts[0]) {
                            case "paymentId" -> "refund.payment.paymentId";
                            case "reservationId" -> "refund.payment.reservation.reservationId";
                            case "paymentNo", "method" -> "refund.payment." + parts[0];
                            case "refundAmount", "cancellationFeeAmount", "fullCancellation" ->
                                    "refund.snapshot." + parts[0];
                            default -> parts[0];
                        };
                orders.add(new Sort.Order(Sort.Direction.fromString(parts[1]), property));
            }
        }

        return orders.isEmpty()
                ? Sort.by(Sort.Direction.DESC, "paymentRefundProcessId")
                : Sort.by(orders);
    }

    private final class RefundRollbackSynchronization implements TransactionSynchronization {

        // 처리 진행 정보.
        private final PaymentRefundProcess process;
        // 예매 식별자.
        private final Long reservationId;
        // 동시성 검증에 사용할 예상 수정 시각.
        private final LocalDateTime expectedUpdatedAt;

        /**
         * 전달받은 값으로 환불 객체를 초기화한다.
         */
        private RefundRollbackSynchronization(PaymentRefundProcess process) {

            this.process = process;
            reservationId = process.getReservation().getReservationId();
            expectedUpdatedAt = process.getUpdatedAt();
        }

        /**
         * 환불 처리에서 트랜잭션 종료 결과에 따른 후속 처리를 수행한다.
         */
        @Override
        public void afterCompletion(int status) {

            if (status != STATUS_ROLLED_BACK || process.getStatus() == PaymentRefundProcessStatus.REQUESTED) return;
            // 이 시점에는 A의 DB 롤백과 잠금 해제가 끝났다. A 실행 중에는 별도 갱신 트랜잭션을 만들지 않는다.
            PaymentRefundRollbackRecord record = PaymentRefundRollbackRecord.builder()
                    .processId(process.getPaymentRefundProcessId())
                    .reservationId(reservationId)
                    .expectedUpdatedAt(expectedUpdatedAt)
                    .observedStatus(process.getStatus())
                    .failureReason(process.getFailureReason() == null
                            ? "예매 취소 트랜잭션이 롤백되었습니다." : process.getFailureReason())
                    .build();
            try {
                paymentRefundRollbackRecorder.record(record);
            } catch (RuntimeException e) {
                // 기록까지 실패해도 B의 스냅샷과 PG 멱등 키로 다음 요청에서 결과를 조회해 복구할 수 있다.
                log.error("환불 롤백 결과 기록 실패: processId={}, errorType={}",
                        record.processId(), e.getClass().getSimpleName());
            }
        }
    }
}

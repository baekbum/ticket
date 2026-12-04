package dev.bum.ticket_service.service.payment.refund;

import dev.bum.common.service.paymentgateway.refund.CardRefundCommand;
import dev.bum.common.service.paymentgateway.refund.PaymentRefundResult;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import dev.bum.common.service.ticket.payment.enums.CardCompany;
import dev.bum.common.service.ticket.payment.enums.PaymentMethod;
import dev.bum.common.service.ticket.payment.enums.PaymentStatus;
import dev.bum.common.service.ticket.reservation.enums.ReservationStatus;
import dev.bum.common.service.ticket.seat.enums.SeatGrade;
import dev.bum.common.service.ticket.seat.enums.SeatStatus;
import dev.bum.common.service.ticket.ticket.enums.TicketStatus;
import dev.bum.ticket_service.audit.AuditContext;
import dev.bum.ticket_service.audit.AuditLog;
import dev.bum.ticket_service.jpa.event.event.Event;
import dev.bum.ticket_service.jpa.payment.card.CardPaymentInfo;
import dev.bum.ticket_service.jpa.payment.payment.Payment;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundHistory;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundHistoryJpaRepository;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundHistoryType;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundProcess;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundProcessJpaRepository;
import dev.bum.ticket_service.jpa.payment.refund.PaymentRefundProcessStatus;
import dev.bum.ticket_service.jpa.reservation.reservation.Reservation;
import dev.bum.ticket_service.jpa.reservation.reservation.ReservationJpaRepository;
import dev.bum.ticket_service.jpa.reservation.reservationDiscount.ReservationDiscountJpaRepository;
import dev.bum.ticket_service.jpa.coupon.userCoupon.UserCouponRepository;
import dev.bum.ticket_service.jpa.seat.Seat;
import dev.bum.ticket_service.jpa.ticket.Ticket;
import dev.bum.ticket_service.jpa.ticket.TicketJpaRepository;
import dev.bum.ticket_service.service.seat.SeatCacheService;
import dev.bum.ticket_service.service.ticket.TicketPurchaseCountService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class PaymentRefundProcessServiceTest {

    @Mock
    private TicketPurchaseCountService ticketPurchaseCountService;

    @InjectMocks
    private PaymentRefundProcessService paymentRefundProcessService;

    @Mock
    private PaymentRefundRollbackRecorder rollbackRecorder;

    @Mock
    private PaymentRefundProcessJpaRepository paymentRefundProcessJpaRepository;

    @Mock
    private PaymentRefundHistoryJpaRepository paymentRefundHistoryJpaRepository;

    @Mock
    private ReservationJpaRepository reservationJpaRepository;

    @Mock
    private TicketJpaRepository ticketJpaRepository;

    @Mock
    private ReservationDiscountJpaRepository reservationDiscountJpaRepository;

    @Mock
    private UserCouponRepository userCouponRepository;

    @Mock
    private SeatCacheService seatCacheService;

    @AfterEach
    void tearDown() {
        AuditContext.clear();
    }

    @ParameterizedTest
    @EnumSource(value = PaymentRefundProcessStatus.class, names = {"GATEWAY_FAILED", "LOCAL_FAILED"})
    void applies_only_matching_pg_success_and_only_once(PaymentRefundProcessStatus status) {
        Reservation reservation = reservation(ReservationStatus.PAID);
        Payment payment = cardPayment(reservation);
        ReflectionTestUtils.setField(payment, "pgPaymentId", "pg-test");
        Ticket first = ticket(1L, reservation, TicketStatus.PAID);
        Ticket second = ticket(2L, reservation, TicketStatus.PAID);
        var process = refundProcess(1L, payment, List.of(first, second), 250000, true, status);
        given(paymentRefundProcessJpaRepository.findReservationIdById(1L)).willReturn(Optional.of(1L));
        given(reservationJpaRepository.findByIdForUpdateNowait(1L)).willReturn(Optional.of(reservation));
        given(paymentRefundProcessJpaRepository.findById(1L)).willReturn(Optional.of(process));
        given(ticketJpaRepository.findAllByTicketIdIn(List.of(1L, 2L))).willReturn(List.of(first, second));
        var command = CardRefundCommand.builder()
                .pgPaymentId("pg-test")
                .refundRequestId("1")
                .amount(BigDecimal.valueOf(250000))
                .build();
        var wrong = PaymentRefundResult.builder()
                .pgPaymentId("pg-test")
                .refundRequestId("1")
                .amount(command.amount())
                .outcome("SUCCEEDED")
                .completedAt(LocalDateTime.now())
                .requestHash("wrong")
                .build();
        assertThatThrownBy(() -> paymentRefundProcessService.applyVerifiedGatewayRefund(1L, wrong))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(process.getStatus()).isEqualTo(status);

        var success = PaymentRefundResult.builder()
                .pgPaymentId("pg-test")
                .refundRequestId("1")
                .amount(command.amount())
                .outcome("SUCCEEDED")
                .completedAt(LocalDateTime.now())
                .requestHash(command.fingerprint())
                .build();
        paymentRefundProcessService.applyVerifiedGatewayRefund(1L, success);
        paymentRefundProcessService.applyVerifiedGatewayRefund(1L, success);
        assertThat(process.getStatus()).isEqualTo(PaymentRefundProcessStatus.LOCAL_SUCCEEDED);
        assertThat(payment.getRefundedAmount()).isEqualTo(250000);
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        then(paymentRefundHistoryJpaRepository).should().save(any(PaymentRefundHistory.class));
    }

    @Test
    @DisplayName("관리자 로컬 수동 완료 메서드는 감사 로그 대상이다")
    void complete_local_has_audit_log() throws NoSuchMethodException {
        Method method = PaymentRefundProcessService.class.getMethod("completeLocal", Long.class);

        AuditLog auditLog = method.getAnnotation(AuditLog.class);

        assertThat(auditLog).isNotNull();
        assertThat(auditLog.action()).isEqualTo("PAYMENT_REFUND_PROCESS_LOCAL_COMPLETE");
        assertThat(auditLog.targetType()).isEqualTo("PAYMENT_REFUND_PROCESS");
    }

    @Test
    @DisplayName("관리자는 GATEWAY_SUCCEEDED 환불 프로세스의 로컬 상태를 수동 완료 처리한다")
    void complete_local_when_gateway_succeeded() {
        Reservation reservation = reservation(ReservationStatus.PAID);
        Payment payment = cardPayment(reservation);
        Ticket firstTicket = ticket(1L, reservation, TicketStatus.PAID);
        Ticket secondTicket = ticket(2L, reservation, TicketStatus.PAID);
        PaymentRefundProcess process = refundProcess(1L, payment, List.of(firstTicket, secondTicket), 250000, true, PaymentRefundProcessStatus.GATEWAY_SUCCEEDED);

        given(paymentRefundProcessJpaRepository.findReservationIdById(1L)).willReturn(Optional.of(1L));
        given(reservationJpaRepository.findByIdForUpdateNowait(1L)).willReturn(Optional.of(reservation));
        given(paymentRefundProcessJpaRepository.findById(1L)).willReturn(Optional.of(process));
        given(ticketJpaRepository.findAllByTicketIdIn(List.of(1L, 2L))).willReturn(List.of(firstTicket, secondTicket));

        paymentRefundProcessService.completeLocal(1L);

        ArgumentCaptor<PaymentRefundHistory> historyCaptor = ArgumentCaptor.forClass(PaymentRefundHistory.class);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.getRefundedAmount()).isEqualTo(250000);
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(firstTicket.getStatus()).isEqualTo(TicketStatus.CANCELLED);
        assertThat(secondTicket.getSeat().getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        assertThat(process.getStatus()).isEqualTo(PaymentRefundProcessStatus.LOCAL_SUCCEEDED);
        assertThat(AuditContext.getBeforeData()).containsEntry("status", "GATEWAY_SUCCEEDED");
        assertThat(AuditContext.getAfterData()).containsEntry("status", "LOCAL_SUCCEEDED");
        then(paymentRefundHistoryJpaRepository).should().save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getRefundAmount()).isEqualTo(250000);
        assertThat(historyCaptor.getValue().getPaymentRefundProcess()).isEqualTo(process);
    }

    @Test
    @DisplayName("전체 예매 취소의 환불액과 수수료를 합산해 결제 정산을 완료한다")
    void complete_local_full_cancellation_with_fee() {
        Reservation reservation = reservation(ReservationStatus.PAID);
        Payment payment = cardPayment(reservation);
        Ticket firstTicket = ticket(1L, reservation, TicketStatus.PAID);
        Ticket secondTicket = ticket(2L, reservation, TicketStatus.PAID);
        PaymentRefundProcess process = refundProcess(
                1L, payment, List.of(firstTicket, secondTicket), 190000, 60000, true,
                PaymentRefundProcessStatus.GATEWAY_SUCCEEDED);

        given(paymentRefundProcessJpaRepository.findReservationIdById(1L)).willReturn(Optional.of(1L));
        given(reservationJpaRepository.findByIdForUpdateNowait(1L)).willReturn(Optional.of(reservation));
        given(paymentRefundProcessJpaRepository.findById(1L)).willReturn(Optional.of(process));
        given(ticketJpaRepository.findAllByTicketIdIn(List.of(1L, 2L))).willReturn(List.of(firstTicket, secondTicket));

        paymentRefundProcessService.completeLocal(1L);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(payment.getRefundedAmount()).isEqualTo(190000);
        assertThat(payment.getCancellationFeeAmount()).isEqualTo(60000);
        assertThat(payment.getRefundableAmount()).isZero();
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
    }

    @Test
    @DisplayName("관리자는 LOCAL_FAILED 환불 프로세스의 로컬 상태를 수동 완료 처리한다")
    void complete_local_when_local_failed() {
        Reservation reservation = reservation(ReservationStatus.PAID);
        Payment payment = virtualAccountPayment(reservation);
        Ticket ticket = ticket(1L, reservation, TicketStatus.PAID);
        PaymentRefundProcess process = refundProcess(1L, payment, List.of(ticket), 100000, false, PaymentRefundProcessStatus.LOCAL_FAILED);

        given(paymentRefundProcessJpaRepository.findReservationIdById(1L)).willReturn(Optional.of(1L));
        given(reservationJpaRepository.findByIdForUpdateNowait(1L)).willReturn(Optional.of(reservation));
        given(paymentRefundProcessJpaRepository.findById(1L)).willReturn(Optional.of(process));
        given(ticketJpaRepository.findAllByTicketIdIn(List.of(1L))).willReturn(List.of(ticket));

        paymentRefundProcessService.completeLocal(1L);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(payment.getRefundedAmount()).isEqualTo(100000);
        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.PARTIALLY_CANCELLED);
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.CANCELLED);
        assertThat(process.getStatus()).isEqualTo(PaymentRefundProcessStatus.LOCAL_SUCCEEDED);
        assertThat(AuditContext.getBeforeData()).containsEntry("status", "LOCAL_FAILED");
        assertThat(AuditContext.getAfterData()).containsEntry("status", "LOCAL_SUCCEEDED");
        then(paymentRefundHistoryJpaRepository).should().save(any(PaymentRefundHistory.class));
    }

    @Test
    void manualCompletionRejectsCancelledTicketBeforeApplyingPaymentRefund() {
        Reservation reservation = reservation(ReservationStatus.PAID);
        Payment payment = cardPayment(reservation);
        Ticket ticket = ticket(1L, reservation, TicketStatus.CANCELLED);
        PaymentRefundProcess process = refundProcess(
                1L, payment, List.of(ticket), 100000, false, PaymentRefundProcessStatus.GATEWAY_SUCCEEDED
        );
        given(paymentRefundProcessJpaRepository.findReservationIdById(1L)).willReturn(Optional.of(1L));
        given(reservationJpaRepository.findByIdForUpdateNowait(1L)).willReturn(Optional.of(reservation));
        given(paymentRefundProcessJpaRepository.findById(1L)).willReturn(Optional.of(process));
        given(ticketJpaRepository.findAllByTicketIdIn(List.of(1L))).willReturn(List.of(ticket));

        assertThatThrownBy(() -> paymentRefundProcessService.completeLocal(1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 취소되었거나 만료된 티켓은 취소할 수 없습니다.");

        assertThat(payment.getRefundedAmount()).isZero();
        then(ticketPurchaseCountService).shouldHaveNoInteractions();
        then(paymentRefundHistoryJpaRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("이미 환불 이력이 저장된 환불 프로세스는 중복 이력 저장을 차단한다")
    void prevent_duplicate_refund_history() {
        Reservation reservation = reservation(ReservationStatus.PAID);
        Payment payment = cardPayment(reservation);
        Ticket ticket = ticket(1L, reservation, TicketStatus.PAID);
        PaymentRefundProcess process = refundProcess(1L, payment, List.of(ticket), 100000, false, PaymentRefundProcessStatus.GATEWAY_SUCCEEDED);

        given(paymentRefundProcessJpaRepository.findReservationIdById(1L)).willReturn(Optional.of(1L));
        given(reservationJpaRepository.findByIdForUpdateNowait(1L)).willReturn(Optional.of(reservation));
        given(paymentRefundProcessJpaRepository.findById(1L)).willReturn(Optional.of(process));
        given(ticketJpaRepository.findAllByTicketIdIn(List.of(1L))).willReturn(List.of(ticket));
        given(paymentRefundHistoryJpaRepository
                .existsByPaymentRefundProcessAndEventType(process, PaymentRefundHistoryType.LOCAL_APPLIED)).willReturn(true);

        assertThatThrownBy(() -> paymentRefundProcessService.completeLocal(1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("이미 환불 이력이 저장된 환불 처리입니다.");

        then(paymentRefundHistoryJpaRepository).should()
                .existsByPaymentRefundProcessAndEventType(process, PaymentRefundHistoryType.LOCAL_APPLIED);
        then(paymentRefundHistoryJpaRepository).shouldHaveNoMoreInteractions();
        assertThat(process.getStatus()).isEqualTo(PaymentRefundProcessStatus.LOCAL_FAILED);
    }

    @Test
    void rollback_recording_log_omits_sensitive_exception_messages_and_causes() {
        Reservation reservation = reservation(ReservationStatus.PAID);
        Payment payment = virtualAccountPayment(reservation);
        Ticket ticket = ticket(1L, reservation, TicketStatus.CANCELLED);
        PaymentRefundProcess process = refundProcess(
                1L, payment, List.of(ticket), 100000, false, PaymentRefundProcessStatus.GATEWAY_SUCCEEDED);
        given(paymentRefundProcessJpaRepository.findReservationIdById(1L)).willReturn(Optional.of(1L));
        given(reservationJpaRepository.findByIdForUpdateNowait(1L)).willReturn(Optional.of(reservation));
        given(paymentRefundProcessJpaRepository.findById(1L)).willReturn(Optional.of(process));
        given(ticketJpaRepository.findAllByTicketIdIn(List.of(1L))).willReturn(List.of(ticket));
        String accountNumber = "123-456-7890";
        String accountHolder = "홍길동";
        String sensitiveMessage = "계좌 " + accountNumber + ", 예금주 " + accountHolder;
        doThrow(new IllegalStateException(sensitiveMessage, new IllegalArgumentException(sensitiveMessage)))
                .when(rollbackRecorder).record(any(PaymentRefundRollbackRecord.class));
        Logger logger = (Logger) LoggerFactory.getLogger(PaymentRefundProcessService.class);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThatThrownBy(() -> paymentRefundProcessService.completeLocal(1L))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(TransactionSynchronizationManager.getSynchronizations()).hasSize(1);
            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }

            then(rollbackRecorder).should().record(any(PaymentRefundRollbackRecord.class));
            assertThat(logs.list).singleElement().satisfies(event -> {
                assertThat(event.getFormattedMessage()).contains("processId=1", "errorType=IllegalStateException")
                        .doesNotContain(accountNumber, accountHolder);
                assertThat(event.getArgumentArray()).doesNotContain(accountNumber, accountHolder);
                assertThat(event.getThrowableProxy()).isNull();
            });
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            logger.detachAppender(logs);
            logs.stop();
        }
    }

    private PaymentRefundProcess refundProcess(
            Long paymentRefundProcessId,
            Payment payment,
            List<Ticket> tickets,
            Integer refundAmount,
            boolean fullCancellation,
            PaymentRefundProcessStatus status
    ) {
        return refundProcess(paymentRefundProcessId, payment, tickets, refundAmount, 0, fullCancellation, status);
    }

    private PaymentRefundProcess refundProcess(
            Long paymentRefundProcessId,
            Payment payment,
            List<Ticket> tickets,
            Integer refundAmount,
            Integer cancellationFeeAmount,
            boolean fullCancellation,
            PaymentRefundProcessStatus status
    ) {
        return PaymentRefundProcess.builder()
                .paymentRefundProcessId(paymentRefundProcessId)
                .payment(payment)
                .refundAmount(refundAmount)
                .cancellationFeeAmount(cancellationFeeAmount)
                .fullCancellation(fullCancellation)
                .selectedTicketIds(tickets.stream()
                        .map(Ticket::getTicketId)
                        .map(String::valueOf)
                        .reduce((left, right) -> left + "," + right)
                        .orElse(""))
                .status(status)
                .retryCount(0)
                .lastTriedAt(LocalDateTime.now())
                .build();
    }

    private Payment cardPayment(Reservation reservation) {
        return Payment.builder()
                .paymentId(1L)
                .reservation(reservation)
                .paymentNo("PAY-1")
                .method(PaymentMethod.CREDIT_CARD)
                .status(PaymentStatus.PAID)
                .amount(250000)
                .refundedAmount(0)
                .cardInfo(CardPaymentInfo.builder()
                        .transactionId("CARD-1")
                        .cardCompany(CardCompany.SHINHAN)
                        .maskedCardNumber("4111-****-****-1111")
                        .build())
                .requestedAt(LocalDateTime.of(2026, 9, 1, 10, 0))
                .build();
    }

    private Payment virtualAccountPayment(Reservation reservation) {
        return Payment.builder()
                .paymentId(1L)
                .reservation(reservation)
                .paymentNo("PAY-1")
                .method(PaymentMethod.BANK_TRANSFER)
                .status(PaymentStatus.PAID)
                .amount(250000)
                .refundedAmount(0)
                .requestedAt(LocalDateTime.of(2026, 9, 1, 10, 0))
                .build();
    }

    private Reservation reservation(ReservationStatus status) {
        return Reservation.builder()
                .reservationId(1L)
                .orderId("ORDER-1")
                .userId("user01")
                .event(event())
                .status(status)
                .reservedAt(LocalDateTime.of(2026, 9, 1, 10, 0))
                .build();
    }

    private Ticket ticket(Long ticketId, Reservation reservation, TicketStatus status) {
        return Ticket.builder()
                .ticketId(ticketId)
                .userId("user01")
                .reservation(reservation)
                .event(reservation.getEvent())
                .seat(seat(ticketId, reservation.getEvent()))
                .status(status)
                .build();
    }

    private Event event() {
        return Event.builder()
                .eventId(1L)
                .title("IU Concert")
                .venue("KSPO Dome")
                .eventDateTime(LocalDateTime.of(2099, 9, 18, 18, 0))
                .build();
    }

    private Seat seat(Long seatId, Event event) {
        return Seat.builder()
                .seatId(seatId)
                .event(event)
                .zone("VIP")
                .seatRow(1)
                .seatCol(seatId.intValue())
                .grade(SeatGrade.VIP)
                .price(125000)
                .status(SeatStatus.RESERVED)
                .build();
    }
}

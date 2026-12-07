package dev.bum.ticket_service.service.payment.virtualAccount;

import dev.bum.ticket_service.service.checkout.payment.virtualAccount.VirtualAccountIssuanceCheckoutService;

import dev.bum.common.service.ticket.event.event.enums.*;
import dev.bum.common.service.ticket.payment.dto.*;
import dev.bum.common.service.ticket.payment.enums.*;
import dev.bum.common.service.ticket.reservation.dto.CancelReservationRequest;
import dev.bum.common.service.ticket.reservation.enums.ReservationStatus;
import dev.bum.common.service.ticket.seat.enums.*;
import dev.bum.common.service.ticket.ticket.enums.TicketStatus;
import dev.bum.ticket_service.feign.paymentgateway.*;
import dev.bum.common.service.paymentgateway.notification.*;
import dev.bum.ticket_service.service.checkout.payment.virtualAccount.VirtualAccountIssuanceCheckoutCommandService;
import dev.bum.ticket_service.service.payment.notification.BankDepositNotificationService;
import dev.bum.ticket_service.service.payment.card.CardPaymentService;
import org.springframework.http.ResponseEntity;
import dev.bum.ticket_service.jpa.coupon.userCoupon.UserCouponRepository;
import dev.bum.ticket_service.jpa.event.event.*;
import dev.bum.ticket_service.jpa.payment.payment.*;
import dev.bum.ticket_service.jpa.payment.virtualAccount.*;
import dev.bum.ticket_service.jpa.reservation.reservation.*;
import dev.bum.ticket_service.jpa.seat.*;
import dev.bum.ticket_service.jpa.ticket.*;
import dev.bum.ticket_service.service.payment.payment.*;
import dev.bum.ticket_service.service.payment.refund.*;
import dev.bum.ticket_service.service.reservation.reservation.ReservationCancellationService;
import dev.bum.ticket_service.service.seat.SeatCacheService;
import dev.bum.ticket_service.service.ticket.TicketPurchaseCountService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql = false)
@ContextConfiguration(classes = VirtualAccountCancelOutboxIntegrationTest.PersistenceConfig.class)
@Import({ReservationCancellationService.class, TicketPurchaseCountService.class, TicketRepositoryImpl.class,
        VirtualAccountCancelOutboxService.class, VirtualAccountCancelOutboxPublisher.class,
        VirtualAccountCancelOutboxCommands.class,
        VirtualAccountCancelOutboxDispatcher.class, VirtualAccountPaymentLockService.class,
        VirtualAccountPaymentService.class, PaymentCompletionService.class, PaymentExpirationService.class,
        BankDepositNotificationService.class, VirtualAccountIssuanceCheckoutCommandService.class,
        VirtualAccountExpirationCommandService.class, PaymentService.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class VirtualAccountCancelOutboxIntegrationTest {

    @MockitoBean dev.bum.ticket_service.service.notification.InAppNotificationService inAppNotifications;
    @Configuration @EnableAutoConfiguration
    @EntityScan(basePackages = "dev.bum.ticket_service.jpa")
    @EnableJpaRepositories(basePackages = "dev.bum.ticket_service.jpa")
    static class PersistenceConfig { }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> "jdbc:h2:mem:va-cancellation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000");
        properties.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        properties.add("spring.datasource.username", () -> "sa");
        properties.add("spring.datasource.password", () -> "");
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired ReservationCancellationService cancellation;
    @Autowired BankDepositNotificationService notifications;
    @Autowired VirtualAccountExpirationCommandService expirations;
    @MockitoBean CardPaymentService cardPayments;
    @Autowired VirtualAccountCancelOutboxPublisher publisher;
    @MockitoSpyBean VirtualAccountCancelOutboxCommands deliveryCommands;
    @MockitoBean dev.bum.ticket_service.feign.paymentgateway.PaymentGatewayTransactionClient transactionGateway;
    @MockitoBean dev.bum.ticket_service.service.checkout.payment.virtualAccount.VirtualAccountIssuanceCheckoutService issuance;
    @Autowired VirtualAccountCancelOutboxDispatcher dispatcher;
    @Autowired VirtualAccountCancelOutboxService enqueue;
    @MockitoSpyBean VirtualAccountCancelOutboxJpaRepository outbox;
    @Autowired ReservationJpaRepository reservations;
    @Autowired PaymentJpaRepository payments;
    @Autowired TicketJpaRepository tickets;
    @Autowired SeatJpaRepository seats;
    @Autowired EventJpaRepository events;
    @Autowired TicketPurchaseLockJpaRepository counts;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;
    @MockitoBean Clock clock;
    @MockitoBean SeatCacheService cache;
    @MockitoBean UserCouponRepository coupons;
    @MockitoBean PaymentRefundProcessService refunds;
    private static final String PG_ID = "20261118550e8400-e29b-41d4-a716-446655440000";
    private static final LocalDateTime DEADLINE = LocalDateTime.of(2026, 10, 28, 23, 59);
    Fixture fixture;

    record Fixture(Long reservationId, Long paymentId, Long ticketId, Long seatId) { }

    @BeforeEach void setup() {
        when(clock.instant()).thenReturn(Instant.parse("2026-10-27T03:00:00Z"));
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Seoul"));
        doReturn(ResponseEntity.ok(cancelledResponse(PG_ID)))
                .when(transactionGateway).cancel(eq(PG_ID), any());
        tx().executeWithoutResult(status -> {
            outbox.deleteAll();
            payments.deleteAll();
            tickets.deleteAll();
            reservations.deleteAll();
            seats.deleteAll();
            counts.deleteAll();
            events.deleteAll();
        });
        fixture = tx().execute(status -> {
            Event event = events.save(Event.builder().artistName("artist").title("event").venue("venue")
                    .eventDateTime(LocalDateTime.of(2026,11,1,18,0)).cancelDeadlineAt(LocalDateTime.of(2026,10,31,18,0))
                    .totalSeats(10).availableSeats(9).status(EventStatus.ON_SALE).maxTicketsPerPerson(4).build());
            Seat seat = seats.save(Seat.builder().event(event).zone("A").seatRow(1).seatCol(1)
                    .grade(SeatGrade.VIP).price(10000).status(SeatStatus.LOCKED).build());
            Reservation reservation = reservations.save(Reservation.builder().event(event).userId("owner")
                    .orderId("ORDER-1").status(ReservationStatus.PENDING_PAYMENT).reservedAt(LocalDateTime.now()).build());
            Ticket ticket = tickets.save(Ticket.builder().event(event).reservation(reservation).userId("owner")
                    .seat(seat).status(TicketStatus.PENDING_PAYMENT).build());
            Payment payment = Payment.builder().reservation(reservation).paymentNo("PAY-1")
                    .method(PaymentMethod.BANK_TRANSFER).status(PaymentStatus.WAITING_DEPOSIT).amount(10000)
                    .idempotencyKey("checkout-1").requestedAt(LocalDateTime.now()).build();
            payment.planGatewayAccount(BankCompany.KB, DEADLINE);
            payment.bindGatewayPayment(PG_ID);
            payment.waitDeposit(BankCompany.KB.getBankName(), "1111-123456", DEADLINE);
            payments.saveAndFlush(payment);
            jdbc.update("insert into ticket_purchase_locks(user_id, limit_scope, scope_key, ticket_count, created_at) values (?, ?, ?, ?, ?)",
                    "owner", "PER_EVENT", event.getEventId().toString(), 1, LocalDateTime.now());
            return new Fixture(reservation.getReservationId(), payment.getPaymentId(), ticket.getTicketId(), seat.getSeatId());
        });
    }

    private TransactionTemplate tx() { return new TransactionTemplate(transactions); }
    private void cancelWithinTransaction() {
        cancellation.cancel(reservations.findByIdForUpdate(fixture.reservationId()).orElseThrow(),
                CancelReservationRequest.builder().selectedTicketIdList(List.of(fixture.ticketId())).build());
    }
    private void cancel() { tx().executeWithoutResult(status -> cancelWithinTransaction()); }
    private VirtualAccountCancelOutbox record() { return outbox.findByPaymentNo("PAY-1").orElseThrow(); }
    private void makeReady() { jdbc.update("update virtual_account_cancel_outbox set next_attempt_at = ?", LocalDateTime.now().minusMinutes(1)); }
    private void assertCancelled() {
        tx().executeWithoutResult(status -> {
            assertThat(reservations.findById(fixture.reservationId()).orElseThrow().getStatus()).isEqualTo(ReservationStatus.CANCELLED);
            assertThat(payments.findById(fixture.paymentId()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.CANCELLED);
            assertThat(tickets.findById(fixture.ticketId()).orElseThrow().getStatus()).isEqualTo(TicketStatus.CANCELLED);
            assertThat(counts.findAll().getFirst().getTicketCount()).isZero();
        });
    }

    @Test
    void cancellationCommitsAllStatesAndOutboxWithoutCallingPg() {
        cancel();
        assertCancelled();
        assertThat(seats.findById(fixture.seatId()).orElseThrow().getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.PENDING);
        verifyNoInteractions(transactionGateway);
        // 같은 잠금 아래 다시 enqueue해도 작업은 하나다.
        tx().executeWithoutResult(status -> enqueue.enqueue(payments.findByIdForUpdate(fixture.paymentId()).orElseThrow()));
        assertThat(outbox.count()).isEqualTo(1);
        dispatcher.retryPendingEvents();
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.DELIVERED);
    }

    @Test
    void rollbackAndOutboxSaveFailurePreserveUnpaidReservation() {
        assertThatThrownBy(() -> tx().executeWithoutResult(status -> {
            cancelWithinTransaction();
            throw new IllegalStateException("커밋 전 실패");
        })).hasMessage("커밋 전 실패");
        assertThat(outbox.count()).isZero();
        assertThat(payments.findById(fixture.paymentId()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.WAITING_DEPOSIT);
        doThrow(new IllegalStateException("Outbox 저장 실패")).when(outbox).save(any(VirtualAccountCancelOutbox.class));
        assertThatThrownBy(this::cancel).hasMessage("Outbox 저장 실패");
        assertThat(outbox.count()).isZero();
        assertThat(reservations.findById(fixture.reservationId()).orElseThrow().getStatus()).isEqualTo(ReservationStatus.PENDING_PAYMENT);
        assertThat(tickets.findById(fixture.ticketId()).orElseThrow().getStatus()).isEqualTo(TicketStatus.PENDING_PAYMENT);
        assertThat(seats.findById(fixture.seatId()).orElseThrow().getStatus()).isEqualTo(SeatStatus.LOCKED);
        assertThat(counts.findAll().getFirst().getTicketCount()).isEqualTo(1);
        verifyNoInteractions(transactionGateway);
    }

    @Test
    void unfinishedRefundPreventsUnpaidCancellationFromOverwritingTheRequest() {
        when(refunds.hasUnfinishedRequest(any(Payment.class))).thenReturn(true);

        assertThatThrownBy(this::cancel)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("입금 대기 예매에 진행 중인 환불 요청이 존재합니다.");

        assertThat(outbox.count()).isZero();
        assertThat(payments.findById(fixture.paymentId()).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.WAITING_DEPOSIT);
        assertThat(reservations.findById(fixture.reservationId()).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.PENDING_PAYMENT);
        assertThat(seats.findById(fixture.seatId()).orElseThrow().getStatus()).isEqualTo(SeatStatus.LOCKED);
        verifyNoInteractions(transactionGateway);
    }

    @Test
    void lostPgResponseRetriesTheSameRequestAndCompletes() {
        cancel();
        AtomicInteger attempts = new AtomicInteger();
        GatewayAccountCancelRequest payload = record().toGatewayRequest(1L);
        doAnswer(invocation -> {
            assertThat(invocation.getArgument(0, String.class)).isEqualTo(PG_ID);
            assertThat(invocation.getArgument(1, GatewayAccountCancelRequest.class)).isEqualTo(payload);
            if (attempts.incrementAndGet() == 1) throw new IllegalStateException("PG 취소 후 응답 유실");
            return ResponseEntity.ok(cancelledResponse(PG_ID));
        }).when(transactionGateway).cancel(eq(PG_ID), any());
        dispatcher.retryPendingEvents();
        assertCancelled();
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.PENDING);
        assertThat(record().getRetryCount()).isEqualTo(1);
        dispatcher.retryPendingEvents();
        assertThat(attempts).hasValue(1);
        makeReady();
        dispatcher.retryPendingEvents();
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.DELIVERED);
        assertThat(record().getLastErrorType()).isNull();
        assertThat(attempts).hasValue(2);
    }

    @Test
    void mismatchedPgResponseDoesNotCompleteOutbox() {
        cancel();
        doReturn(ResponseEntity.ok(cancelledResponse("OTHER")))
                .when(transactionGateway).cancel(eq(PG_ID), any());
        dispatcher.retryPendingEvents();
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.PENDING);
        assertThat(record().getRetryCount()).isEqualTo(1);
    }

    @Test
    void deliveryCommitFailureLeavesWorkForSafeRetry() {
        cancel();
        AtomicInteger attempts = new AtomicInteger();
        doThrow(new IllegalStateException("완료 커밋 실패")).doCallRealMethod()
                .when(deliveryCommands).delivered(anyLong(), anyLong(), eq("CANCELLED"), eq("CANCELLED_BEFORE_DEPOSIT"));
        doAnswer(invocation -> {
            attempts.incrementAndGet();
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return ResponseEntity.ok(cancelledResponse(PG_ID));
        }).when(transactionGateway).cancel(eq(PG_ID), any());
        dispatcher.retryPendingEvents();
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.PENDING);
        makeReady();
        dispatcher.retryPendingEvents();
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.DELIVERED);
        assertThat(attempts).hasValue(2);
    }

    @Test
    void lateDepositAndExpirationCannotReviveCancellationOrReleaseResoldSeat() {
        cancel();
        Long buyerTicket = tx().execute(status -> {
            Seat seat = seats.findByIdForUpdate(fixture.seatId()).orElseThrow();
            seat.reserved();
            Reservation buyer = reservations.save(Reservation.builder().event(seat.getEvent()).userId("buyer")
                    .orderId("ORDER-2").status(ReservationStatus.PAID).reservedAt(LocalDateTime.now()).build());
            return tickets.save(Ticket.builder().reservation(buyer).event(seat.getEvent()).seat(seat).userId("buyer")
                    .status(TicketStatus.PAID).build()).getTicketId();
        });
        assertThat(notifications.receive(depositEvent()).outcome())
                .isEqualTo(BankDepositNotificationResponse.Outcome.RESERVATION_CANCELLED);
        assertThat(expirations.expireIfConfirmed(candidate(), expiredResponse())).isFalse();
        assertCancelled();
        assertThat(tickets.findById(buyerTicket).orElseThrow().getStatus()).isEqualTo(TicketStatus.PAID);
        assertThat(seats.findById(fixture.seatId()).orElseThrow().getStatus()).isEqualTo(SeatStatus.RESERVED);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void depositAndPgExpirationWaitForCancellation(boolean expiration) throws Exception {
        CountDownLatch locked = new CountDownLatch(1), release = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            try {
                Future<?> cancel = pool.submit(() -> tx().executeWithoutResult(status -> {
                    cancelWithinTransaction();
                    locked.countDown();
                    await(release);
                }));
                await(locked);
                Future<Object> operation = pool.submit(() -> expiration
                        ? expirations.expireIfConfirmed(candidate(), expiredResponse())
                        : notifications.receive(depositEvent()));

                assertThatThrownBy(() -> operation.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                release.countDown();
                cancel.get(10, TimeUnit.SECONDS);

                if (expiration) {
                    assertThat(operation.get(10, TimeUnit.SECONDS)).isEqualTo(false);
                } else {
                    assertThat(((BankDepositNotificationResponse) operation.get(10, TimeUnit.SECONDS)).outcome())
                            .isEqualTo(BankDepositNotificationResponse.Outcome.RESERVATION_CANCELLED);
                }
            } finally { release.countDown(); }
        }

        assertCancelled();
    }

    @Test
    void concurrentWorkersDeliverOnlyOnce() throws Exception {
        cancel();
        CountDownLatch sending = new CountDownLatch(1), release = new CountDownLatch(1);
        Long id = record().getOutboxId();
        doAnswer(invocation -> {
            sending.countDown(); await(release);
            return ResponseEntity.ok(cancelledResponse(PG_ID));
        }).when(transactionGateway).cancel(eq(PG_ID), any());
        try (var pool = Executors.newFixedThreadPool(2)) {
            try {
                var first = pool.submit(() -> publisher.deliver(id));
                await(sending);
                var second = pool.submit(() -> publisher.deliver(id));
                second.get(3, TimeUnit.SECONDS);
                release.countDown(); first.get(10, TimeUnit.SECONDS); second.get(10, TimeUnit.SECONDS);
            } finally { release.countDown(); }
        }
        verify(transactionGateway, times(1)).cancel(eq(PG_ID), any());
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.DELIVERED);
    }

    @Test
    void unsupportedUnlinkedOutboxIsNotSentOrMarkedDelivered() {
        cancel();
        jdbc.update("update virtual_account_cancel_outbox set bank_company = null where outbox_id = ?",
                record().getOutboxId());

        publisher.deliver(record().getOutboxId());

        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.PENDING);
        assertThat(record().getRetryCount()).isEqualTo(1);
        assertThat(record().getLastErrorType()).isEqualTo("IllegalStateException");
        verifyNoInteractions(transactionGateway, issuance);
        assertCancelled();
    }

    @Test
    void expiredLeaseCanBeReclaimedAndAStaleWorkerCannotCompleteOrFailTheNewAttempt() {
        cancel();
        Long id = record().getOutboxId();
        VirtualAccountCancelOutbox first = deliveryCommands.claimDelivery(id);
        assertThat(deliveryCommands.claimDelivery(id)).isNull();
        jdbc.update("update virtual_account_cancel_outbox set lease_until = ? where outbox_id = ?",
                LocalDateTime.now().minusMinutes(1), id);
        VirtualAccountCancelOutbox second = deliveryCommands.claimDelivery(id);
        assertThat(second.getDeliveryAttempt()).isEqualTo(first.getDeliveryAttempt() + 1);
        deliveryCommands.delivered(id, first.getDeliveryAttempt(), null, null);
        deliveryCommands.failed(id, first.getDeliveryAttempt(), "LATE_FAILURE", LocalDateTime.now());
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.PENDING);
        assertThat(record().getDeliveryAttempt()).isEqualTo(second.getDeliveryAttempt());
        assertThat(record().getLastErrorType()).isNull();
        deliveryCommands.delivered(id, second.getDeliveryAttempt(), null, null);
        assertThat(record().getStatus()).isEqualTo(VirtualAccountCancelOutboxStatus.DELIVERED);
    }

    private GatewayAccountCancelResponse cancelledResponse(String id) {
        return GatewayAccountCancelResponse.builder()
                .pgPaymentId(id)
                .paymentNo("PAY-1")
                .eventId(id + ":CANCEL:INITIAL")
                .status("CANCELLED")
                .reason("CANCELLED_BEFORE_DEPOSIT")
                .pgStatus("CANCELLED")
                .cancelledAt(LocalDateTime.of(2026, 10, 27, 12, 0))
                .fundsReturned(false)
                .build();
    }

    private BankDepositNotification depositEvent() {
        return BankDepositNotification.builder()
                .version(1)
                .eventId(PG_ID + ":DEPOSIT:INITIAL")
                .merchantId(1L)
                .pgPaymentId(PG_ID)
                .merchantPaymentNo("PAY-1")
                .buyerReference("owner")
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .status(PaymentStatus.PAID)
                .amount(BigDecimal.valueOf(10000))
                .accountNumber("1111-123456")
                .bankCompany(BankCompany.KB)
                .depositorName("입금자")
                .depositedAt(LocalDateTime.of(2026, 10, 27, 12, 0))
                .build();
    }

    private VirtualAccountExpirationCandidate candidate() {
        return new VirtualAccountExpirationCandidate(fixture.paymentId(), "PAY-1", PG_ID);
    }

    private GatewayPaymentPrepareResponse expiredResponse() {
        return GatewayPaymentPrepareResponse.builder()
                .pgPaymentId(PG_ID)
                .merchantId(1L)
                .paymentNo("PAY-1")
                .buyerReference("owner")
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .bankCompany(BankCompany.KB)
                .amount(BigDecimal.valueOf(10000))
                .expiresAt(DEADLINE)
                .status("EXPIRED")
                .build();
    }

    private static void await(CountDownLatch latch) {
        try { if (!latch.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("동시성 테스트 대기 시간 초과"); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
    }
}

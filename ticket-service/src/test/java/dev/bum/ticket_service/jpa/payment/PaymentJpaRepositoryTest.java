package dev.bum.ticket_service.jpa.payment;

import dev.bum.ticket_service.jpa.payment.payment.Payment;
import dev.bum.ticket_service.jpa.payment.payment.PaymentJpaRepository;
import dev.bum.ticket_service.jpa.payment.virtualAccount.VirtualAccountPaymentInfo;

import dev.bum.common.service.ticket.event.event.enums.EventStatus;
import dev.bum.common.service.ticket.payment.enums.PaymentMethod;
import dev.bum.common.service.ticket.payment.enums.PaymentStatus;
import dev.bum.common.service.ticket.reservation.enums.ReservationStatus;
import dev.bum.ticket_service.jpa.event.event.Event;
import dev.bum.ticket_service.jpa.event.event.EventJpaRepository;
import dev.bum.ticket_service.jpa.reservation.reservation.Reservation;
import dev.bum.ticket_service.jpa.reservation.reservation.ReservationJpaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class PaymentJpaRepositoryTest {

    @Autowired
    private PaymentJpaRepository paymentJpaRepository;

    @Autowired
    private ReservationJpaRepository reservationJpaRepository;

    @Autowired
    private EventJpaRepository eventJpaRepository;

    @Test
    @DisplayName("멱등 키는 결제 준비 건마다 유일해야 한다")
    void idempotency_key_must_be_unique() {
        Event event = eventJpaRepository.save(event());
        Reservation firstReservation = reservationJpaRepository.save(reservation("order-1", "user01", event));
        Reservation secondReservation = reservationJpaRepository.save(reservation("order-2", "user01", event));

        paymentJpaRepository.save(payment(firstReservation, "PAY-1", "idem-1"));

        assertThatThrownBy(() -> {
            paymentJpaRepository.saveAndFlush(payment(secondReservation, "PAY-2", "idem-1"));
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("가상계좌 번호는 결제 건마다 유일해야 한다")
    void account_number_must_be_unique() {
        Event event = eventJpaRepository.save(event());
        Reservation firstReservation = reservationJpaRepository.save(reservation("order-1", "user01", event));
        Reservation secondReservation = reservationJpaRepository.save(reservation("order-2", "user01", event));

        paymentJpaRepository.save(virtualAccountPayment(firstReservation, "PAY-1", "idem-1", "1111-2222"));

        assertThatThrownBy(() -> {
            paymentJpaRepository.saveAndFlush(virtualAccountPayment(secondReservation, "PAY-2", "idem-2", "1111-2222"));
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("가상계좌 목록은 카드 결제를 제외하고 최신순 정렬과 상태·결제번호 검색을 지원한다")
    void virtual_account_list_is_filtered_and_sorted() {
        Event event = eventJpaRepository.save(event());
        Reservation first = reservationJpaRepository.save(reservation("order-1", "user01", event));
        Reservation second = reservationJpaRepository.save(reservation("order-2", "user01", event));
        Reservation third = reservationJpaRepository.save(reservation("order-3", "user01", event));
        Reservation fourth = reservationJpaRepository.save(reservation("order-4", "user01", event));

        Payment older = virtualAccountPayment(first, "PAY-OLD", "idem-1", "1111-2222");
        Payment newer = virtualAccountPayment(second, "PAY-NEW", "idem-2", "3333-4444");
        Payment expired = virtualAccountPayment(third, "PAY-EXPIRED", "idem-3", "5555-6666");
        paymentJpaRepository.save(older);
        paymentJpaRepository.save(newer);
        paymentJpaRepository.save(expired);
        paymentJpaRepository.save(payment(fourth, "PAY-CARD", "idem-4"));
        // 요청 시각이 같으면 생성 순서(paymentId)의 역순으로 보여준다.
        var pageable = PageRequest.of(0, 2, Sort.by(Sort.Order.desc("requestedAt"), Sort.Order.desc("paymentId")));

        var page = paymentJpaRepository.findByMethod(PaymentMethod.BANK_TRANSFER, pageable);

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(Payment::getPaymentNo).containsExactly("PAY-EXPIRED", "PAY-NEW");
        assertThat(paymentJpaRepository.findByMethodAndStatusAndPaymentNoContainingIgnoreCase(
                PaymentMethod.BANK_TRANSFER, PaymentStatus.WAITING_DEPOSIT, "new", pageable).getContent())
                .extracting(Payment::getPaymentNo).containsExactly("PAY-NEW");
    }

    @Test
    @DisplayName("발급된 계좌번호의 존재 여부를 확인하고 null은 계좌번호와 일치하지 않는다")
    void exists_by_virtual_account_number() {
        Event event = eventJpaRepository.save(event());
        Reservation first = reservationJpaRepository.save(reservation("order-1", "user01", event));
        Reservation second = reservationJpaRepository.save(reservation("order-2", "user01", event));
        paymentJpaRepository.save(virtualAccountPayment(first, "PAY-BANK", "idem-1", "1111-2222"));
        paymentJpaRepository.save(payment(second, "PAY-CARD", "idem-2"));

        assertThat(paymentJpaRepository.existsByAccountNumber("1111-2222")).isTrue();
        assertThat(paymentJpaRepository.existsByAccountNumber("3333-4444")).isFalse();
        assertThat(paymentJpaRepository.existsByAccountNumber(null)).isFalse();
    }

    private Event event() {
        return Event.builder()
                .artistName("IU")
                .title("IU Concert")
                .venue("KSPO Dome")
                .eventDateTime(LocalDateTime.of(2026, 9, 18, 18, 0))
                .totalSeats(100)
                .availableSeats(100)
                .status(EventStatus.ON_SALE)
                .maxTicketsPerPerson(4)
                .build();
    }

    private Reservation reservation(String orderId, String userId, Event event) {
        return Reservation.builder()
                .orderId(orderId)
                .userId(userId)
                .event(event)
                .status(ReservationStatus.PENDING_PAYMENT)
                .tickets(new ArrayList<>())
                .reservedAt(LocalDateTime.of(2026, 7, 27, 12, 0))
                .build();
    }

    private Payment payment(Reservation reservation, String paymentNo, String idempotencyKey) {
        return Payment.builder()
                .reservation(reservation)
                .paymentNo(paymentNo)
                .method(PaymentMethod.CREDIT_CARD)
                .status(PaymentStatus.READY)
                .amount(180000)
                .idempotencyKey(idempotencyKey)
                .requestedAt(LocalDateTime.of(2026, 7, 27, 12, 0))
                .build();
    }

    private Payment virtualAccountPayment(Reservation reservation, String paymentNo, String idempotencyKey, String accountNumber) {
        return Payment.builder()
                .reservation(reservation)
                .paymentNo(paymentNo)
                .method(PaymentMethod.BANK_TRANSFER)
                .status(PaymentStatus.WAITING_DEPOSIT)
                .amount(180000)
                .idempotencyKey(idempotencyKey)
                .virtualAccountInfo(VirtualAccountPaymentInfo.builder()
                        .bankName("KB")
                        .accountNumber(accountNumber)
                        .depositorName("user01")
                        .build())
                .requestedAt(LocalDateTime.of(2026, 7, 27, 12, 0))
                .expiresAt(LocalDateTime.of(2026, 7, 28, 12, 0))
                .build();
    }
}

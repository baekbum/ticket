package dev.bum.ticket_service.jpa.payment.refund;

import dev.bum.ticket_service.jpa.reservation.reservation.Reservation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRefundProcessJpaRepository
        extends JpaRepository<PaymentRefundProcess, Long>,
                JpaSpecificationExecutor<PaymentRefundProcess> {

    List<PaymentRefundProcess> findByRefundPaymentReservationOrderByPaymentRefundProcessIdDesc(Reservation reservation);

    Optional<PaymentRefundProcess> findBySanctionCaseId(Long sanctionCaseId);

    @Query("select p.refund.payment.reservation.reservationId from PaymentRefundProcess p"
            + " where p.paymentRefundProcessId = :id")
    Optional<Long> findReservationIdById(@Param("id") Long id);

    Optional<PaymentRefundProcess> findFirstByRefundPaymentReservationAndStatusInOrderByPaymentRefundProcessIdDesc(
            Reservation reservation,
            Collection<PaymentRefundProcessStatus> statuses
    );
}

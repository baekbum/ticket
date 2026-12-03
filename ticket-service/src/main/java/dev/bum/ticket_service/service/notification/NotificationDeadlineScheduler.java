package dev.bum.ticket_service.service.notification;

import dev.bum.common.service.ticket.coupon.coupon.enums.UserCouponStatus;
import dev.bum.common.service.ticket.payment.enums.PaymentMethod;
import dev.bum.common.service.ticket.payment.enums.PaymentStatus;
import dev.bum.ticket_service.jpa.coupon.userCoupon.UserCoupon;
import dev.bum.ticket_service.jpa.coupon.userCoupon.UserCouponJpaRepository;
import dev.bum.ticket_service.jpa.payment.payment.Payment;
import dev.bum.ticket_service.jpa.payment.payment.PaymentJpaRepository;
import dev.bum.ticket_service.jpa.reservation.reservation.Reservation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class NotificationDeadlineScheduler {

    private static final PageRequest BATCH = PageRequest.of(0, 100);
    private static final List<Integer> COUPON_REMINDER_DAYS = List.of(0, 7);

    private final UserCouponJpaRepository coupons;
    private final PaymentJpaRepository payments;
    private final InAppNotificationService notifications;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.notification.reminder-delay-ms:60000}")
    @Transactional
    public void remindCoupons() {
        LocalDate today = LocalDate.now(clock);

        for (int days : COUPON_REMINDER_DAYS) {
            LocalDate reminderDate = today.plusDays(days);
            long cursor = 0;
            List<Long> ids;
            do {
                ids = coupons.findReminderCandidateIds(UserCouponStatus.ISSUED, cursor,
                        reminderDate.atStartOfDay(), reminderDate.plusDays(1).atStartOfDay(), BATCH);
                for (Long id : ids) {
                    UserCoupon coupon = coupons.findByIdForUpdate(id).orElse(null);
                    if (coupon == null || coupon.getStatus() != UserCouponStatus.ISSUED) {
                        continue;
                    }
                    LocalDateTime deadline = coupon.getExpiresAt();
                    if (deadline != null && deadline.toLocalDate().equals(reminderDate)
                            && deadline.isAfter(LocalDateTime.now(clock))) {
                        notifications.couponReminder(coupon.getUserId(), id, deadline, days, clock.instant());
                    }
                }
                if (!ids.isEmpty()) {
                    cursor = ids.getLast();
                }
            } while (ids.size() == BATCH.getPageSize());
        }
    }

    @Scheduled(fixedDelayString = "${app.notification.reminder-delay-ms:60000}")
    @Transactional
    public void remindDeposits() {
        LocalDate today = LocalDate.now(clock);
        long cursor = 0;
        List<Long> ids;
        do {
            ids = payments.findDepositReminderCandidateIds(cursor, PaymentMethod.BANK_TRANSFER,
                    PaymentStatus.WAITING_DEPOSIT, LocalDateTime.now(clock), today.plusDays(1).atStartOfDay(), BATCH);
            for (Long id : ids) {
                Payment payment = payments.findByIdForUpdate(id).orElse(null);
                if (payment == null || payment.getMethod() != PaymentMethod.BANK_TRANSFER
                        || payment.getStatus() != PaymentStatus.WAITING_DEPOSIT) {
                    continue;
                }
                LocalDateTime deadline = payment.getGatewayExpiresAt() != null
                        ? payment.getGatewayExpiresAt() : payment.getExpiresAt();
                if (deadline != null && deadline.toLocalDate().equals(today)
                        && deadline.isAfter(LocalDateTime.now(clock))) {
                    Reservation reservation = payment.getReservation();
                    notifications.depositReminder(reservation.getUserId(), id,
                            reservation.getEvent().getTitle(), deadline, clock.instant());
                }
            }
            if (!ids.isEmpty()) {
                cursor = ids.getLast();
            }
        } while (ids.size() == BATCH.getPageSize());
    }
}

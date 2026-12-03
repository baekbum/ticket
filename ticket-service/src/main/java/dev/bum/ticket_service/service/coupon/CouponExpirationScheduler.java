package dev.bum.ticket_service.service.coupon;

import dev.bum.ticket_service.jpa.coupon.coupon.CouponRepository;
import dev.bum.common.service.ticket.coupon.coupon.enums.UserCouponStatus;
import dev.bum.ticket_service.jpa.coupon.userCoupon.UserCoupon;
import dev.bum.ticket_service.jpa.coupon.userCoupon.UserCouponJpaRepository;
import dev.bum.ticket_service.service.notification.InAppNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class CouponExpirationScheduler {

    // 쿠폰 데이터를 조회하고 저장하는 레포지토리.
    private final CouponRepository couponRepository;
    // 사용자 쿠폰 데이터를 조회하고 저장하는 레포지토리.
    private final UserCouponJpaRepository userCoupons;
    private final InAppNotificationService notifications;
    private final Clock clock;

    /**
     * 만료 시각이 지난 쿠폰 정책과 사용자 쿠폰을 주기적으로 만료 처리한다.
     */
    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void expireCouponData() {

        Instant requestedAt = clock.instant();
        LocalDateTime now = LocalDateTime.ofInstant(requestedAt, clock.getZone());

        long expiredCouponCount = couponRepository.expireExpiredCoupons(now);
        long expiredUserCouponCount = expireUserCoupons(now, requestedAt);

        if (expiredCouponCount > 0 || expiredUserCouponCount > 0) {
            log.info("[COUPON][EXPIRE] expiredCoupons={}, expiredUserCoupons={}, now={}",
                    expiredCouponCount, expiredUserCouponCount, now);
        }
    }

    private long expireUserCoupons(LocalDateTime now, Instant requestedAt) {
        PageRequest batch = PageRequest.of(0, 100);
        long cursor = 0;
        long count = 0;
        List<UserCoupon> expired;
        do {
            expired = userCoupons.findByStatusAndUserCouponIdGreaterThanAndExpiresAtBeforeOrderByUserCouponId(
                    UserCouponStatus.ISSUED, cursor, now, batch);
            for (UserCoupon coupon : expired) {
                coupon.expire();
                notifications.couponExpired(coupon.getUserId(), coupon.getUserCouponId(), coupon.getExpiresAt(), requestedAt);
            }
            if (!expired.isEmpty()) {
                cursor = expired.getLast().getUserCouponId();
                count += expired.size();
            }
        } while (expired.size() == batch.getPageSize());
        return count;
    }
}

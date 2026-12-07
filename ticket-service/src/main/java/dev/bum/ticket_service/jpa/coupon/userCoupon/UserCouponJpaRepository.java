package dev.bum.ticket_service.jpa.coupon.userCoupon;

import dev.bum.common.service.ticket.coupon.coupon.enums.UserCouponStatus;
import dev.bum.ticket_service.jpa.coupon.coupon.Coupon;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserCouponJpaRepository extends JpaRepository<UserCoupon, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select uc from UserCoupon uc where uc.userCouponId = :userCouponId")
    Optional<UserCoupon> findByIdForUpdate(@Param("userCouponId") Long userCouponId);

    @Query("""
            select uc.userCouponId from UserCoupon uc
            where uc.status = :status and uc.userCouponId > :afterId
              and uc.expiresAt >= :start and uc.expiresAt < :end
            order by uc.userCouponId
            """)
    List<Long> findReminderCandidateIds(
            @Param("status") UserCouponStatus status, @Param("afterId") long afterId,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
            Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<UserCoupon> findByStatusAndUserCouponIdGreaterThanAndExpiresAtBeforeOrderByUserCouponId(
            UserCouponStatus status, Long afterId, LocalDateTime now, Pageable page);

    List<UserCoupon> findByUserId(String userId);

    Optional<UserCoupon> findByUserIdAndCoupon(String userId, Coupon coupon);
}

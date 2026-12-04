package dev.bum.ticket_service.jpa.coupon.coupon;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface CouponJpaRepository extends JpaRepository<Coupon, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Coupon> findByCouponId(Long couponId);

    boolean existsByCode(String code);

    boolean existsByCodeAndCouponIdNot(String code, Long couponId);
}

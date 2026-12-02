package dev.bum.ticket_service.jpa.coupon.userCoupon;

import dev.bum.common.service.ticket.coupon.coupon.dto.UserCouponResponse;
import dev.bum.common.service.ticket.coupon.coupon.dto.UpdateUserCouponRequest;
import dev.bum.common.service.ticket.coupon.coupon.enums.UserCouponStatus;
import dev.bum.ticket_service.jpa.coupon.coupon.Coupon;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 특정 사용자가 실제로 보유한 쿠폰.
 */
@Entity
@Table(
        name = "user_coupons",
        uniqueConstraints = @UniqueConstraint(name = "uk_user_coupons_user_coupon", columnNames = {"user_id", "coupon_id"})
)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserCoupon {

    // 날짜와 시각을 표시하는 형식.
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // 사용자에게 발급된 쿠폰 식별자.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_coupon_id")
    private Long userCouponId;

    // 쿠폰을 보유한 사용자 ID.
    @Column(name = "user_id", nullable = false)
    private String userId;

    // 이 사용자가 발급받은 쿠폰 정책.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "coupon_id", nullable = false)
    private Coupon coupon;

    // 사용자 쿠폰의 발급/사용/만료/취소 상태.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private UserCouponStatus status;

    // 사용자에게 쿠폰이 발급된 시각.
    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt;

    // 사용자가 예매에 쿠폰을 사용한 시각.
    @Column(name = "used_at")
    private LocalDateTime usedAt;

    // 사용자 쿠폰의 만료 시각.
    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    // 사용자 쿠폰 row가 생성된 시각.
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // 사용자 쿠폰 상태가 마지막으로 변경된 시각.
    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    // 외부 응답에 사용할 DTO로 변환한다.
    public UserCouponResponse toResponse() {

        return UserCouponResponse.builder()
                .userCouponId(this.userCouponId)
                .userId(this.userId)
                .coupon(this.coupon != null ? this.coupon.toResponse() : null)
                .status(this.status)
                .issuedAt(formatDateTime(this.issuedAt))
                .usedAt(formatDateTime(this.usedAt))
                .expiresAt(formatDateTime(this.expiresAt))
                .build();
    }

    // 쿠폰을 사용 상태로 변경한다.
    public void use(LocalDateTime usedAt) {

        this.status = UserCouponStatus.USED;
        this.usedAt = usedAt != null ? usedAt : LocalDateTime.now();
    }

    public void expire() {
        this.status = UserCouponStatus.EXPIRED;
    }

    // 사용한 쿠폰을 다시 사용 가능한 상태로 복원한다.
    public void restore(LocalDateTime now) {

        LocalDateTime currentTime = now != null ? now : LocalDateTime.now();

        if (this.expiresAt != null && this.expiresAt.isBefore(currentTime)) {
            this.status = UserCouponStatus.EXPIRED;
        } else {
            this.status = UserCouponStatus.ISSUED;
        }

        this.usedAt = null;
    }

    // 사용자 쿠폰을 수정한다.
    public void update(UpdateUserCouponRequest request) {

        if (request.getStatus() != null) {
            this.status = request.getStatus();
        }

        this.expiresAt = request.getExpiresAt();
    }

    // 날짜와 시각을 응답 표시 형식으로 변환한다.
    private String formatDateTime(LocalDateTime dateTime) {

        return dateTime != null ? dateTime.format(DATE_TIME_FORMATTER) : null;
    }
}

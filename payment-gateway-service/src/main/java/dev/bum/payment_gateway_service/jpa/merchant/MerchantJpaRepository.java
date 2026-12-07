package dev.bum.payment_gateway_service.jpa.merchant;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MerchantJpaRepository extends JpaRepository<Merchant, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Merchant m where m.merchantId = :merchantId")
    Optional<Merchant> findByIdForUpdate(@Param("merchantId") Long merchantId);
}

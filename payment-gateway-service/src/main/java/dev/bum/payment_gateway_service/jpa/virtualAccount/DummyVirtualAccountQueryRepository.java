package dev.bum.payment_gateway_service.jpa.virtualAccount;

import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

public interface DummyVirtualAccountQueryRepository {

    List<String> findUnnotifiedDepositIds(Pageable pageable);

    // 후보의 PG ID를 조회한다. 실제 만료 처리는 건별 트랜잭션에서 계좌를 잠근다.
    List<String> findLinkedExpirationCandidates(
            LocalDateTime now, String afterId, VirtualAccountPaymentStatus status, Pageable pageable
    );
}

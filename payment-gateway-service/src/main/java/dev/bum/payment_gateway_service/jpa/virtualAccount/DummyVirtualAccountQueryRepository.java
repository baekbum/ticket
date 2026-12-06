package dev.bum.payment_gateway_service.jpa.virtualAccount;

import org.springframework.data.domain.Pageable;

import java.util.List;

public interface DummyVirtualAccountQueryRepository {

    List<String> findUnnotifiedDepositIds(Pageable pageable);
}

package dev.bum.user_service.jpa.outbox;

import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

public interface UserOutboxEventQueryRepository {

    List<Long> findReadyIds(UserOutboxStatus status, LocalDateTime now, Pageable pageable);
}

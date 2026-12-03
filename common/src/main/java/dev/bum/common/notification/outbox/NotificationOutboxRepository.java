package dev.bum.common.notification.outbox;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, Long> {

    @Query("""
            select n.outboxId from NotificationOutbox n
            where n.producer = :producer and n.nextAttemptAt <= :now
            order by n.outboxId
            """)
    List<Long> findReadyIds(@Param("producer") String producer, @Param("now") Instant now, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from NotificationOutbox n where n.outboxId = :id")
    Optional<NotificationOutbox> findByIdForUpdate(@Param("id") Long outboxId);
}

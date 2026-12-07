package dev.bum.user_service.jpa.outbox;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserOutboxEventJpaRepository extends JpaRepository<UserOutboxEvent, Long>, UserOutboxEventQueryRepository {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from UserOutboxEvent e where e.outboxId = :id")
    Optional<UserOutboxEvent> findByIdForUpdate(@Param("id") Long id);

    boolean existsByUserIdAndStatusAndOutboxIdLessThan(String userId, UserOutboxStatus status, Long id);

}

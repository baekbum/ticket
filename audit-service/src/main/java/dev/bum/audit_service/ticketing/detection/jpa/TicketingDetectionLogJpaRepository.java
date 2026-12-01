package dev.bum.audit_service.ticketing.detection.jpa;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface TicketingDetectionLogJpaRepository extends JpaRepository<TicketingDetectionLogEntity, Long>,
        JpaSpecificationExecutor<TicketingDetectionLogEntity> {

    @Modifying
    @Query(value = """
            insert into ticketing_detection_log (
                event_id, user_id, session_key_hash, detection_type, trace_id, evidence, occurred_at
            ) values (
                :eventId, :userId, :sessionKeyHash, :detectionType, :traceId, cast(:evidence as jsonb), :occurredAt
            ) on conflict (event_id, user_id, session_key_hash, detection_type) do nothing
            """, nativeQuery = true)
    void insertIfAbsent(
            @Param("eventId") Long eventId,
            @Param("userId") String userId,
            @Param("sessionKeyHash") String sessionKeyHash,
            @Param("detectionType") String detectionType,
            @Param("traceId") String traceId,
            @Param("evidence") String evidence,
            @Param("occurredAt") OffsetDateTime occurredAt
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select log from TicketingDetectionLogEntity log where log.id = :id")
    Optional<TicketingDetectionLogEntity> findLockedById(@Param("id") long id);
}

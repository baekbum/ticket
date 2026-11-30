package dev.bum.audit_service.ticketing.explanation.jpa;

import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Action;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface TicketingExplanationHistoryJpaRepository extends JpaRepository<TicketingExplanationHistoryEntity, Long> {

    @Query("""
            select h.action as action, h.roundNumber as roundNumber, h.actorId as actorId, h.note as note,
                   d.id as detectionLogId, d.occurredAt as detectedAt, h.createdAt as createdAt
            from TicketingExplanationHistoryEntity h
            left join h.detectionLog d
            where h.explanation.id = :caseId
            order by h.id
            """)
    List<HistoryRow> findHistoryByCaseId(@Param("caseId") long caseId);

    interface HistoryRow {
        Action getAction();

        int getRoundNumber();

        String getActorId();

        String getNote();

        Long getDetectionLogId();

        Instant getDetectedAt();

        Instant getCreatedAt();
    }
}

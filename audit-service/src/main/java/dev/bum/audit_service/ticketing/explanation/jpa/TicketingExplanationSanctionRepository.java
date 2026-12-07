package dev.bum.audit_service.ticketing.explanation.jpa;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TicketingExplanationSanctionRepository extends JpaRepository<TicketingExplanationSanctionEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "0"))
    @Query("select s from TicketingExplanationSanctionEntity s where s.caseId = :caseId")
    Optional<TicketingExplanationSanctionEntity> findLockedByCaseId(@Param("caseId") long caseId);
}

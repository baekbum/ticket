package dev.bum.audit_service.ticketing.explanation.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TicketingExplanationSanctionRepository extends JpaRepository<TicketingExplanationSanctionEntity, Long> {

    @Query(value = "select * from ticketing_explanation_sanction where case_id = :caseId for update nowait", nativeQuery = true)
    Optional<TicketingExplanationSanctionEntity> findLockedByCaseId(@Param("caseId") long caseId);
}

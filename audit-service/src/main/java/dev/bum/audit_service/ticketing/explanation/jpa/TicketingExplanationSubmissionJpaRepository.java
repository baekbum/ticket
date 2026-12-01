package dev.bum.audit_service.ticketing.explanation.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketingExplanationSubmissionJpaRepository extends JpaRepository<TicketingExplanationSubmissionEntity, Long> {

    List<TicketingExplanationSubmissionEntity> findAllByExplanationIdOrderByRoundNumberAsc(long caseId);
}

package dev.bum.audit_service.ticketing.explanation.jpa;

import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface TicketingExplanationSearchRepository {

    Page<TicketingExplanationEntity> selectByCond(Long eventId, String userId, Status status, Pageable pageable);

    Page<TicketingExplanationEntity> selectMine(String userId, Pageable pageable);
}

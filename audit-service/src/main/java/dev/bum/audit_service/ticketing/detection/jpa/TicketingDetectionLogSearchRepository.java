package dev.bum.audit_service.ticketing.detection.jpa;

import dev.bum.common.service.audit.dto.TicketingDetectionLogCondRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface TicketingDetectionLogSearchRepository {

    Page<TicketingDetectionLogEntity> selectByCond(TicketingDetectionLogCondRequest cond, Pageable pageable);
}

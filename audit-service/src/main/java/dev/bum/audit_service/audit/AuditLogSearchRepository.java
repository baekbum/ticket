package dev.bum.audit_service.audit;

import dev.bum.common.service.audit.dto.AuditLogCondRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface AuditLogSearchRepository {

    Page<AuditLogEntity> selectByCond(AuditLogCondRequest cond, Pageable pageable);
}

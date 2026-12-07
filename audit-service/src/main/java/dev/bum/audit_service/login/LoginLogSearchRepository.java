package dev.bum.audit_service.login;

import dev.bum.common.service.audit.dto.LoginLogCondRequest;
import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface LoginLogSearchRepository {

    Page<LoginLogEntity> selectByCond(LoginLogCondRequest cond, Pageable pageable);

    Page<LoginLogEntity> selectMine(String normalizedLoginId, LocalDateTime occurredFrom, Pageable pageable);
}

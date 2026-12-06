package dev.bum.admin_service.kafka.dlq.history;

import dev.bum.admin_service.kafka.dlq.dto.request.DlqMessageHandleHistoryCondRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface DlqMessageHandleHistorySearchRepository {

    Page<DlqMessageHandleHistory> selectByCond(DlqMessageHandleHistoryCondRequest cond, Pageable pageable);
}

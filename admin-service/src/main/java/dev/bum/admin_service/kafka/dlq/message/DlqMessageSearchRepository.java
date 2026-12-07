package dev.bum.admin_service.kafka.dlq.message;

import java.util.List;
import org.springframework.data.domain.Pageable;

public interface DlqMessageSearchRepository {

    List<DlqMessage> selectByCond(String dltTopic, Integer partition, Long fromOffset, DlqMessageStatus status, Pageable pageable);
}

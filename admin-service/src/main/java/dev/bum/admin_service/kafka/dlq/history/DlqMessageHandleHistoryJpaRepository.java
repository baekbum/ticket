package dev.bum.admin_service.kafka.dlq.history;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DlqMessageHandleHistoryJpaRepository extends JpaRepository<DlqMessageHandleHistory, Long>, DlqMessageHandleHistorySearchRepository {

    Optional<DlqMessageHandleHistory> findTopByDltTopicAndPartitionNoAndMessageOffsetAndStatusOrderByHandledAtDesc(
            String dltTopic,
            int partitionNo,
            long messageOffset,
            DlqMessageHandleStatus status
    );

    Optional<DlqMessageHandleHistory> findTopByDltTopicAndPartitionNoAndMessageOffsetOrderByHandledAtDesc(
            String dltTopic,
            int partitionNo,
            long messageOffset
    );
}

package dev.bum.audit_service.ticketing.explanation.jpa;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TicketingExplanationRepository extends JpaRepository<TicketingExplanationEntity, Long>,
        JpaSpecificationExecutor<TicketingExplanationEntity> {

    @Override
    @EntityGraph(attributePaths = "detectionLog")
    Page<TicketingExplanationEntity> findAll(Specification<TicketingExplanationEntity> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "detectionLog")
    Optional<TicketingExplanationEntity> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TicketingExplanationEntity> findByDetectionLogId(long detectionLogId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from TicketingExplanationEntity c where c.id = :id")
    Optional<TicketingExplanationEntity> findLockedById(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from TicketingExplanationEntity c
            where c.id = :id and c.explanationRequestedAt is not null
                and exists (select l.id from TicketingDetectionLogEntity l
                            where l.id = c.detectionLog.id and l.userId = :owner)
            """)
    Optional<TicketingExplanationEntity> findOwnedForUpdate(@Param("id") long id, @Param("owner") String owner);

    @EntityGraph(attributePaths = "detectionLog")
    Optional<TicketingExplanationEntity> findByIdAndDetectionLogUserIdAndExplanationRequestedAtIsNotNull(long id, String userId);
}

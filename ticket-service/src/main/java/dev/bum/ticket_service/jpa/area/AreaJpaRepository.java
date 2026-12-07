package dev.bum.ticket_service.jpa.area;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AreaJpaRepository extends JpaRepository<Area, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Area a where a.areaId = :areaId")
    Optional<Area> findByIdForUpdate(@Param("areaId") Long areaId);

    @Query("select a.event.eventId from Area a where a.areaId = :areaId")
    Optional<Long> findEventIdByAreaId(@Param("areaId") Long areaId);

    boolean existsByEvent_EventId(Long eventId);

    Optional<Area> findByEvent_EventIdAndLayoutKey(Long eventId, String layoutKey);

    List<Area> findByEvent_EventIdIn(List<Long> eventIds);

    void deleteByEvent_EventId(Long eventId);
}

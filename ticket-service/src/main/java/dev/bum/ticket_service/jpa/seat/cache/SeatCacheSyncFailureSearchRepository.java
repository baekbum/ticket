package dev.bum.ticket_service.jpa.seat.cache;

import dev.bum.common.service.ticket.seat.dto.SeatCacheSyncFailureCondRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SeatCacheSyncFailureSearchRepository {

    Page<SeatCacheSyncFailure> selectByCond(SeatCacheSyncFailureCondRequest cond, Pageable pageable);
}

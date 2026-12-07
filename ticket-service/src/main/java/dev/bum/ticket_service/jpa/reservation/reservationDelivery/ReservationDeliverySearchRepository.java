package dev.bum.ticket_service.jpa.reservation.reservationDelivery;

import dev.bum.common.service.ticket.reservation.dto.ReservationDeliveryCondRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ReservationDeliverySearchRepository {

    Page<ReservationDelivery> selectByCond(ReservationDeliveryCondRequest cond, Pageable pageable);
}

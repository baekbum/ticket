package dev.bum.ticket_service.service.event.event;

import dev.bum.ticket_service.exception.event.EventLayoutLockedException;
import dev.bum.ticket_service.jpa.event.event.Event;
import dev.bum.ticket_service.jpa.event.event.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Service
@RequiredArgsConstructor
public class EventLayoutGuard {

    private final EventRepository events;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireEditable(Collection<Long> eventIds) {

        List<Event> lockedEvents = eventIds.stream()
                .distinct()
                .sorted()
                .map(events::selectByIdForUpdate)
                .toList();

        LocalDateTime now = LocalDateTime.now(clock);
        for (Event event : lockedEvents) {
            if (saleHasStarted(event, now)) {
                throw new EventLayoutLockedException(
                        event.getEventId() + "번 회차는 판매가 시작되어 구역·좌석을 변경할 수 없습니다.");
            }
        }
    }

    public void validateSaleStartChange(Event event, LocalDateTime requestedStart) {

        if (requestedStart != null && !requestedStart.equals(event.getSaleStartAt())
                && saleHasStarted(event, LocalDateTime.now(clock))) {
            throw new EventLayoutLockedException("판매가 시작된 회차의 판매 시작 시각은 변경할 수 없습니다.");
        }
    }

    private boolean saleHasStarted(Event event, LocalDateTime now) {
        return event.getSaleStartAt() != null && !now.isBefore(event.getSaleStartAt());
    }
}

package dev.bum.ticket_service.service.event;

import dev.bum.ticket_service.exception.event.EventLayoutLockedException;
import dev.bum.ticket_service.jpa.event.event.Event;
import dev.bum.ticket_service.jpa.event.event.EventRepository;
import dev.bum.ticket_service.service.event.event.EventLayoutGuard;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

class EventLayoutGuardTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 10, 0);

    private final EventRepository events = mock(EventRepository.class);
    private final EventLayoutGuard guard = new EventLayoutGuard(events, Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE));

    @Test
    void allowsChangesBeforeSalesStartAndForUnscheduledEvents() {
        given(events.selectByIdForUpdate(1L)).willReturn(event(1L, NOW.plusSeconds(1)));
        given(events.selectByIdForUpdate(2L)).willReturn(event(2L, null));

        assertThatCode(() -> guard.requireEditable(List.of(1L, 2L))).doesNotThrowAnyException();
    }

    @Test
    void rejectsAtTheSaleStartAndLocksDistinctEventsInIdOrder() {
        given(events.selectByIdForUpdate(1L)).willReturn(event(1L, NOW.plusSeconds(1)));
        given(events.selectByIdForUpdate(2L)).willReturn(event(2L, NOW));

        assertThatThrownBy(() -> guard.requireEditable(List.of(2L, 1L, 2L)))
                .isInstanceOf(EventLayoutLockedException.class)
                .hasMessageContaining("2번 회차");

        InOrder locks = inOrder(events);
        locks.verify(events).selectByIdForUpdate(1L);
        locks.verify(events).selectByIdForUpdate(2L);
        locks.verifyNoMoreInteractions();
    }

    @Test
    void rejectsChangesEvenAfterTheSaleWindowHasClosed() {
        given(events.selectByIdForUpdate(1L)).willReturn(Event.builder()
                .eventId(1L).saleStartAt(NOW.minusDays(2)).saleEndAt(NOW.minusDays(1)).build());

        assertThatThrownBy(() -> guard.requireEditable(List.of(1L))).isInstanceOf(EventLayoutLockedException.class);
    }

    private Event event(Long id, LocalDateTime saleStartAt) {
        return Event.builder().eventId(id).saleStartAt(saleStartAt).build();
    }
}

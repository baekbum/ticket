package dev.bum.ticket_service.jpa.event;

import dev.bum.common.service.ticket.event.event.dto.EventCardResponse;
import dev.bum.common.service.ticket.event.event.dto.EventCondRequest;
import dev.bum.common.service.ticket.event.event.dto.InsertEventRequest;
import dev.bum.common.service.ticket.event.event.dto.UpdateEventRequest;
import dev.bum.common.service.ticket.event.event.enums.EventGenre;
import dev.bum.common.service.ticket.event.event.enums.EventSearchField;
import dev.bum.common.service.ticket.event.event.enums.EventRegion;
import dev.bum.common.service.ticket.event.event.enums.EventStatus;
import dev.bum.common.service.ticket.event.event.enums.EventTheme;
import dev.bum.common.service.ticket.event.event.enums.TicketLimitScope;
import dev.bum.ticket_service.config.QuerydslConfig;
import dev.bum.ticket_service.exception.event.EventDuplicateException;
import dev.bum.ticket_service.exception.event.EventNotExistException;
import dev.bum.ticket_service.jpa.event.event.Event;
import dev.bum.ticket_service.jpa.event.event.EventJpaRepository;
import dev.bum.ticket_service.jpa.event.event.EventRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Transactional
@Import({EventRepositoryImpl.class, QuerydslConfig.class})
@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class EventRepositoryImplTest {

    @Autowired
    private EventRepositoryImpl eventRepository;

    @Autowired
    private EventJpaRepository jpaRepository;

    @BeforeEach
    void setUp() {
        jpaRepository.save(event("IU", "IU Concert", "KSPO Dome", LocalDateTime.of(2026, 9, 18, 18, 0)));
        jpaRepository.save(event("AKMU", "AKMU Concert", "Olympic Hall", LocalDateTime.of(2026, 10, 1, 18, 0)));
    }

    @Test
    @DisplayName("이벤트 등록")
    void event_insert() {
        InsertEventRequest info = insertRequest("BTS", "BTS Concert", "Main Stadium", LocalDateTime.of(2026, 11, 1, 19, 0));

        Event response = eventRepository.insert(info);

        assertThat(response.getEventId()).isNotNull();
        assertThat(response.getArtistName()).isEqualTo("BTS");
        assertThat(response.getTitle()).isEqualTo("BTS Concert");
        assertThat(response.getVenue()).isEqualTo("Main Stadium");
        assertThat(response.getAvailableSeats()).isEqualTo(30000);
        assertThat(response.getStatus()).isEqualTo(EventStatus.ON_SALE);
        assertThat(response.getTicketLimitScope()).isEqualTo(TicketLimitScope.PER_GROUP);
        assertThat(response.getQueueAdmissionSize()).isEqualTo(1000);
        assertThat(response.toResponse().getQueueAdmissionSize()).isEqualTo(1000);
    }

    @Test
    void explicit_null_admission_size_uses_default_and_partial_update_keeps_existing_size() {
        InsertEventRequest info = insertRequest("BTS", "BTS Concert", "Main Stadium", LocalDateTime.of(2027, 1, 1, 19, 0));
        info.setQueueAdmissionSize(null);
        Event event = eventRepository.insert(info);
        assertThat(event.getQueueAdmissionSize()).isEqualTo(1000);

        Event lockedEvent = eventRepository.selectByIdForUpdate(event.getEventId());
        lockedEvent.update(UpdateEventRequest.builder().queueAdmissionSize(250).build());
        lockedEvent.update(UpdateEventRequest.builder().title("Updated Concert").build());
        jpaRepository.flush();

        assertThat(eventRepository.selectById(event.getEventId()).toResponse().getQueueAdmissionSize()).isEqualTo(250);
    }

    @Test
    void non_positive_admission_size_is_rejected_on_insert_and_update() {
        InsertEventRequest info = insertRequest("BTS", "BTS Concert", "Main Stadium", LocalDateTime.of(2027, 1, 1, 19, 0));
        info.setQueueAdmissionSize(0);
        assertThatThrownBy(() -> eventRepository.insert(info)).isInstanceOf(IllegalArgumentException.class);

        Event existing = jpaRepository.findAll().getFirst();
        Event lockedEvent = eventRepository.selectByIdForUpdate(existing.getEventId());
        assertThatThrownBy(() -> lockedEvent.update(UpdateEventRequest.builder().queueAdmissionSize(-1).build()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void search_matches_each_field_and_all_with_literal_case_insensitive_keywords() {
        assertThat(eventRepository.search("concert", EventSearchField.TITLE, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
        assertThat(eventRepository.search("iu", EventSearchField.ARTIST, PageRequest.of(0, 10)).getContent())
                .extracting(EventCardResponse::getArtistName).containsExactly("IU");
        assertThat(eventRepository.search("olympic", EventSearchField.VENUE, PageRequest.of(0, 10)).getContent())
                .extracting(EventCardResponse::getVenue).containsExactly("Olympic Hall");
        assertThat(eventRepository.search("Dome", EventSearchField.ALL, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(1);
        assertThat(eventRepository.search("Dome", EventSearchField.TITLE, PageRequest.of(0, 10)).getContent()).isEmpty();
        assertThat(eventRepository.search("%", EventSearchField.ALL, PageRequest.of(0, 10)).getContent()).isEmpty();
        assertThat(eventRepository.search("_", EventSearchField.ALL, PageRequest.of(0, 10)).getContent()).isEmpty();
    }

    @Test
    void search_groups_schedules_and_paginates_per_performance() {
        jpaRepository.save(event("IU", "IU Concert", "KSPO Dome", LocalDateTime.of(2026, 9, 19, 18, 0)));
        Page<EventCardResponse> first = eventRepository.search("Concert", EventSearchField.ALL, PageRequest.of(0, 1));
        Page<EventCardResponse> second = eventRepository.search("Concert", EventSearchField.ALL, PageRequest.of(1, 1));
        assertThat(first.getTotalElements()).isEqualTo(2);
        assertThat(first.getTotalPages()).isEqualTo(2);
        assertThat(first.getContent()).extracting(EventCardResponse::getArtistName).containsExactly("AKMU");
        assertThat(second.getContent()).singleElement().satisfies(card -> {
            assertThat(card.getArtistName()).isEqualTo("IU");
            assertThat(card.getEventStartDate()).isEqualTo(LocalDate.of(2026, 9, 18));
            assertThat(card.getEventEndDate()).isEqualTo(LocalDate.of(2026, 9, 19));
        });
    }

    @Test
    @DisplayName("동일한 이벤트 등록 시 예외 발생")
    void event_insert_duplicate() {
        InsertEventRequest info = insertRequest("IU", "IU Concert", "KSPO Dome", LocalDateTime.of(2026, 9, 18, 18, 0));

        assertThatThrownBy(() -> eventRepository.insert(info))
                .isInstanceOf(EventDuplicateException.class);
    }

    @Test
    @DisplayName("중복 이벤트가 없으면 중복 체크 통과")
    void is_exist_success() {
        EventCondRequest cond = EventCondRequest.builder()
                .artistName("BTS")
                .title("BTS Concert")
                .venue("Main Stadium")
                .eventDate(LocalDate.of(2026, 11, 1))
                .status(EventStatus.ON_SALE)
                .build();

        eventRepository.isExist(cond);
    }

    @Test
    @DisplayName("ID로 이벤트 조회")
    void event_select_by_id() {
        Event saved = jpaRepository.save(event("BTS", "BTS Concert", "Main Stadium", LocalDateTime.of(2026, 11, 1, 19, 0)));

        Event response = eventRepository.selectById(saved.getEventId());

        assertThat(response.getEventId()).isEqualTo(saved.getEventId());
        assertThat(response.getTitle()).isEqualTo("BTS Concert");
    }

    @Test
    @DisplayName("존재하지 않는 ID 조회 시 예외 발생")
    void event_select_by_id_fail() {
        assertThatThrownBy(() -> eventRepository.selectById(999L))
                .isInstanceOf(EventNotExistException.class);
    }

    @Test
    @DisplayName("조건으로 이벤트 조회")
    void event_select_by_cond() {
        EventCondRequest cond = EventCondRequest.builder()
                .artistName("IU")
                .eventDate(LocalDate.of(2026, 9, 18))
                .status(EventStatus.ON_SALE)
                .build();

        Page<Event> response = eventRepository.selectByCond(cond, PageRequest.of(0, 10));

        assertThat(response.getTotalElements()).isEqualTo(1);
        assertThat(response.getContent().get(0).getArtistName()).isEqualTo("IU");
    }

    @Test
    @DisplayName("기간 조건으로 이벤트 조회")
    void event_select_by_date_range() {
        EventCondRequest cond = EventCondRequest.builder()
                .eventDateFrom(LocalDate.of(2026, 9, 1))
                .eventDateTo(LocalDate.of(2026, 9, 30))
                .build();

        Page<Event> response = eventRepository.selectByCond(cond, PageRequest.of(0, 10));

        assertThat(response.getTotalElements()).isEqualTo(1);
        assertThat(response.getContent().get(0).getTitle()).isEqualTo("IU Concert");
    }

    @Test
    @DisplayName("정렬 조건으로 이벤트 조회")
    void event_select_by_cond_with_sort() {
        EventCondRequest cond = EventCondRequest.builder().build();

        Page<Event> response = eventRepository.selectByCond(
                cond,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "eventDateTime"))
        );

        assertThat(response.getContent()).hasSize(2);
        assertThat(response.getContent().get(0).getTitle()).isEqualTo("AKMU Concert");
        assertThat(response.getContent().get(1).getTitle()).isEqualTo("IU Concert");
    }

    @Test
    @DisplayName("遺꾨쪟 議곌굔?쇰줈 ?대깽??議고쉶")
    void event_select_by_category_cond() {
        EventCondRequest cond = EventCondRequest.builder()
                .genre(EventGenre.CONCERT)
                .region(EventRegion.SEOUL)
                .theme(EventTheme.IDOL)
                .build();

        Page<Event> response = eventRepository.selectByCond(cond, PageRequest.of(0, 10));

        assertThat(response.getTotalElements()).isEqualTo(2);
        assertThat(response.getContent())
                .extracting(Event::getGenre)
                .containsOnly(EventGenre.CONCERT);
    }

    @Test
    @DisplayName("예매 제한 범위 조건으로 이벤트 조회")
    void event_select_by_ticket_limit_scope() {
        EventCondRequest cond = EventCondRequest.builder()
                .ticketLimitScope(TicketLimitScope.PER_EVENT)
                .build();

        Page<Event> response = eventRepository.selectByCond(cond, PageRequest.of(0, 10));

        assertThat(response.getTotalElements()).isEqualTo(2);
        assertThat(response.getContent())
                .extracting(Event::getTicketLimitScope)
                .containsOnly(TicketLimitScope.PER_EVENT);
    }

    @Test
    @DisplayName("판매중인 예정 이벤트를 그룹별 공연 기간이 빠른 순으로 제한 조회")
    void event_select_soonest_on_sale() {
        jpaRepository.deleteAll();
        LocalDateTime now = LocalDateTime.of(2026, 9, 18, 12, 0);
        jpaRepository.save(event("Past", "Past Event", "Past Venue", LocalDateTime.of(2026, 9, 18, 11, 0)));
        Event first = jpaRepository.save(event("First", "First Event", "Venue 1", LocalDateTime.of(2026, 9, 18, 18, 0)));
        jpaRepository.save(event("First", "First Event", "Venue 1", LocalDateTime.of(2026, 9, 20, 18, 0)));
        Event second = jpaRepository.save(event("Second", "Second Event", "Venue 2", LocalDateTime.of(2026, 9, 19, 18, 0)));
        jpaRepository.save(event("Cancelled", "Cancelled Event", "Venue 3", LocalDateTime.of(2026, 9, 18, 16, 0), EventStatus.CANCELLED));
        jpaRepository.save(event("Sold Out", "Sold Out Event", "Venue 4", LocalDateTime.of(2026, 9, 18, 17, 0), EventStatus.SOLD_OUT));

        List<EventCardResponse> response = eventRepository.selectSoonestOnSaleCards(now, 2);

        assertThat(response).extracting(EventCardResponse::getEventGroupCode)
                .containsExactly(first.getEventGroupCode(), second.getEventGroupCode());
        assertThat(response.get(0).getEventStartDate()).isEqualTo(LocalDate.of(2026, 9, 18));
        assertThat(response.get(0).getEventEndDate()).isEqualTo(LocalDate.of(2026, 9, 20));
    }

    @Test
    @DisplayName("洹몃９ 肄붾뱶濡?媛숈? 怨듭뿰 ?뚯감 議고쉶")
    void event_select_by_group_code() {
        Event saved = jpaRepository.save(event("IU", "IU Concert", "KSPO Dome", LocalDateTime.of(2026, 9, 19, 17, 0)));
        EventCondRequest cond = EventCondRequest.builder()
                .eventGroupCode(saved.getEventGroupCode())
                .build();

        Page<Event> response = eventRepository.selectByCond(cond, PageRequest.of(0, 10));

        assertThat(response.getTotalElements()).isEqualTo(2);
        assertThat(response.getContent())
                .extracting(Event::getEventGroupCode)
                .containsOnly(saved.getEventGroupCode());
    }

    @Test
    @DisplayName("이벤트 정보 수정")
    void event_update() {
        Event saved = jpaRepository.save(event("BTS", "BTS Concert", "Main Stadium", LocalDateTime.of(2026, 11, 1, 19, 0)));
        UpdateEventRequest info = UpdateEventRequest.builder()
                .title("Updated BTS Concert")
                .venue("Updated Stadium")
                .totalSeats(35000)
                .availableSeats(34000)
                .status(EventStatus.SOLD_OUT)
                .ticketLimitScope(TicketLimitScope.PER_GROUP)
                .build();

        Event response = eventRepository.selectByIdForUpdate(saved.getEventId());
        response.update(info);

        assertThat(response.getTitle()).isEqualTo("Updated BTS Concert");
        assertThat(response.getVenue()).isEqualTo("Updated Stadium");
        assertThat(response.getTotalSeats()).isEqualTo(35000);
        assertThat(response.getAvailableSeats()).isEqualTo(34000);
        assertThat(response.getStatus()).isEqualTo(EventStatus.SOLD_OUT);
        assertThat(response.getTicketLimitScope()).isEqualTo(TicketLimitScope.PER_GROUP);
        assertThat(response.getQueueAdmissionSize()).isEqualTo(1000);
        assertThat(response.toResponse().getQueueAdmissionSize()).isEqualTo(1000);
    }

    @Test
    @DisplayName("공연 일시가 지난 이벤트는 마감 상태로 변경")
    void close_events_after_event_date_time() {
        jpaRepository.deleteAll();
        LocalDateTime now = LocalDateTime.of(2026, 9, 20, 0, 0);
        Event onSaleEvent = jpaRepository.save(event("Past", "On Sale", "Venue 1", LocalDateTime.of(2026, 9, 19, 18, 0)));
        Event saleEndedEvent = jpaRepository.save(event("Past", "Sale Ended", "Venue 2", LocalDateTime.of(2026, 9, 19, 19, 0), EventStatus.SALE_ENDED));
        Event soldOutEvent = jpaRepository.save(event("Past", "Sold Out", "Venue 3", LocalDateTime.of(2026, 9, 19, 20, 0), EventStatus.SOLD_OUT));
        Event cancelledEvent = jpaRepository.save(event("Past", "Cancelled", "Venue 4", LocalDateTime.of(2026, 9, 19, 21, 0), EventStatus.CANCELLED));

        int updatedCount = jpaRepository.closeEventsAfterEventDateTime(
                List.of(EventStatus.ON_SALE, EventStatus.SALE_ENDED, EventStatus.SOLD_OUT),
                EventStatus.CLOSED,
                now
        );

        assertThat(updatedCount).isEqualTo(3);
        assertThat(jpaRepository.findById(onSaleEvent.getEventId()).orElseThrow().getStatus()).isEqualTo(EventStatus.CLOSED);
        assertThat(jpaRepository.findById(saleEndedEvent.getEventId()).orElseThrow().getStatus()).isEqualTo(EventStatus.CLOSED);
        assertThat(jpaRepository.findById(soldOutEvent.getEventId()).orElseThrow().getStatus()).isEqualTo(EventStatus.CLOSED);
        assertThat(jpaRepository.findById(cancelledEvent.getEventId()).orElseThrow().getStatus()).isEqualTo(EventStatus.CANCELLED);
    }

    @Test
    @DisplayName("판매 종료 시각이 지난 판매중 이벤트는 판매 종료 상태로 변경")
    void end_sales_after_sale_end_at() {
        jpaRepository.deleteAll();
        LocalDateTime now = LocalDateTime.of(2026, 9, 23, 0, 0);
        Event onSaleEvent = jpaRepository.save(event("Sale", "Expired", "Venue 1", LocalDateTime.of(2026, 9, 23, 18, 0)));
        Event soldOutEvent = jpaRepository.save(event("Sale", "Sold Out", "Venue 2", LocalDateTime.of(2026, 9, 23, 19, 0), EventStatus.SOLD_OUT));
        Event cancelledEvent = jpaRepository.save(event("Sale", "Cancelled", "Venue 3", LocalDateTime.of(2026, 9, 23, 20, 0), EventStatus.CANCELLED));

        int updatedCount = jpaRepository.endSalesAfterSaleEndAt(
                EventStatus.ON_SALE,
                EventStatus.SALE_ENDED,
                now
        );

        assertThat(updatedCount).isEqualTo(1);
        assertThat(jpaRepository.findById(onSaleEvent.getEventId()).orElseThrow().getStatus()).isEqualTo(EventStatus.SALE_ENDED);
        assertThat(jpaRepository.findById(soldOutEvent.getEventId()).orElseThrow().getStatus()).isEqualTo(EventStatus.SOLD_OUT);
        assertThat(jpaRepository.findById(cancelledEvent.getEventId()).orElseThrow().getStatus()).isEqualTo(EventStatus.CANCELLED);
    }

    @Test
    @DisplayName("이벤트 삭제")
    void event_delete() {
        Event saved = jpaRepository.save(event("BTS", "BTS Concert", "Main Stadium", LocalDateTime.of(2026, 11, 1, 19, 0)));

        Event deleted = eventRepository.delete(saved.getEventId());

        assertThat(deleted.getEventId()).isEqualTo(saved.getEventId());
        assertThatThrownBy(() -> eventRepository.selectById(saved.getEventId()))
                .isInstanceOf(EventNotExistException.class);
    }

    private Event event(String artistName, String title, String venue, LocalDateTime eventDateTime) {
        return event(artistName, title, venue, eventDateTime, EventStatus.ON_SALE);
    }

    private Event event(String artistName, String title, String venue, LocalDateTime eventDateTime, EventStatus status) {
        return Event.builder()
                .artistName(artistName)
                .title(title)
                .eventGroupCode("GROUP-" + artistName + "-" + title + "-" + venue)
                .description(title + " description")
                .venue(venue)
                .venueAddress("Seoul")
                .eventDateTime(eventDateTime)
                .saleStartAt(eventDateTime.minusMonths(1))
                .saleEndAt(eventDateTime.minusDays(1))
                .cancelDeadlineAt(eventDateTime.minusDays(1))
                .runningMinutes(120)
                .ageLimit(12)
                .totalSeats(30000)
                .availableSeats(30000)
                .status(status)
                .maxTicketsPerPerson(4)
                .genre(EventGenre.CONCERT)
                .region(EventRegion.SEOUL)
                .theme(EventTheme.IDOL)
                .build();
    }

    private InsertEventRequest insertRequest(String artistName, String title, String venue, LocalDateTime eventDateTime) {
        return InsertEventRequest.builder()
                .artistName(artistName)
                .title(title)
                .eventGroupCode("GROUP-" + artistName + "-" + title + "-" + venue)
                .description(title + " description")
                .venue(venue)
                .venueAddress("Seoul")
                .eventDateTime(eventDateTime)
                .saleStartAt(eventDateTime.minusMonths(1))
                .saleEndAt(eventDateTime.minusDays(1))
                .cancelDeadlineAt(eventDateTime.minusDays(1))
                .runningMinutes(120)
                .ageLimit(12)
                .totalSeats(30000)
                .maxTicketsPerPerson(4)
                .ticketLimitScope(TicketLimitScope.PER_GROUP)
                .genre(EventGenre.CONCERT)
                .region(EventRegion.SEOUL)
                .theme(EventTheme.IDOL)
                .build();
    }
}

package dev.bum.ticket_service.service;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.ticket.area.dto.AreaCondRequest;
import dev.bum.common.service.ticket.area.dto.AreaResponse;
import dev.bum.common.service.ticket.area.dto.DeleteAreaBulkRequest;
import dev.bum.common.service.ticket.area.dto.InsertAreaRequest;
import dev.bum.common.service.ticket.area.dto.UpdateAreaRequest;
import dev.bum.common.service.ticket.area.enums.AreaStatus;
import dev.bum.common.service.ticket.event.eventLayout.dto.EventLayoutResponse;
import dev.bum.common.service.ticket.seat.enums.SeatGrade;
import dev.bum.ticket_service.exception.area.AreaLayoutAlreadyExistsException;
import dev.bum.ticket_service.exception.event.EventLayoutLockedException;
import dev.bum.ticket_service.jpa.area.Area;
import dev.bum.ticket_service.jpa.area.AreaJpaRepository;
import dev.bum.ticket_service.jpa.area.AreaRepository;
import dev.bum.ticket_service.jpa.event.event.Event;
import dev.bum.ticket_service.jpa.event.event.EventRepository;
import dev.bum.ticket_service.jpa.event.eventLayout.EventLayout;
import dev.bum.ticket_service.jpa.event.eventLayout.EventLayoutJpaRepository;
import dev.bum.ticket_service.jpa.seat.SeatJpaRepository;
import dev.bum.ticket_service.service.area.AreaManagementService;
import dev.bum.ticket_service.service.area.SvgLayoutSanitizer;
import dev.bum.ticket_service.service.event.event.EventLayoutGuard;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class AreaManagementServiceTest {

    @InjectMocks
    private AreaManagementService areaManagementService;

    @Spy
    private SvgLayoutSanitizer svgLayoutSanitizer = new SvgLayoutSanitizer();

    @Mock
    private AreaRepository repository;

    @Mock
    private AreaJpaRepository areaJpaRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private EventLayoutJpaRepository layoutJpaRepository;

    @Mock
    private SeatJpaRepository seatJpaRepository;

    @Mock
    private EventLayoutGuard eventLayoutGuard;

    @Test
    void forceReplacementChecksAllEventsBeforeDeletingAnyLayout() {
        given(eventRepository.selectByEventGroupCode("IU_2026"))
                .willReturn(List.of(Event.builder().eventId(1L).build(), Event.builder().eventId(2L).build()));
        willThrow(new EventLayoutLockedException("판매 시작")).given(eventLayoutGuard).requireEditable(List.of(1L, 2L));

        assertThatThrownBy(() -> areaManagementService.insertSvgByEventGroupCode("IU_2026", svgFile(), true))
                .isInstanceOf(EventLayoutLockedException.class);

        then(seatJpaRepository).shouldHaveNoInteractions();
        then(layoutJpaRepository).shouldHaveNoInteractions();
        then(repository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("SVG 파일로 이벤트 그룹 구역 등록")
    void insert_svg() throws Exception {
        MockMultipartFile svgFile = new MockMultipartFile("svgFile", "layout.svg", "image/svg+xml",
                new String(svgFile().getBytes(), StandardCharsets.UTF_8)
                        .replace("</svg>", "<script>alert(1)</script><image href='https://evil.test'/></svg>")
                        .getBytes(StandardCharsets.UTF_8));
        Event event = event();

        given(eventRepository.selectByEventGroupCode("IU_2026")).willReturn(List.of(event));
        given(layoutJpaRepository.existsByEvent_EventId(1L)).willReturn(false);
        given(areaJpaRepository.existsByEvent_EventId(1L)).willReturn(false);
        given(eventRepository.selectById(1L)).willReturn(event);
        given(layoutJpaRepository.findByEvent_EventId(1L)).willReturn(Optional.empty());
        given(layoutJpaRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
        given(repository.insert(argThat(area -> area != null && "VIP".equals(area.getAreaName())))).willReturn(area(1L, "VIP", "vip-main"));
        given(repository.insert(argThat(area -> area != null && "R".equals(area.getAreaName())))).willReturn(area(2L, "R", "R"));

        List<AreaResponse> response = areaManagementService.insertSvgByEventGroupCode("IU_2026", svgFile, false);

        assertThat(response).hasSize(2);
        assertThat(response).extracting(AreaResponse::getAreaName).containsExactly("VIP", "R");
        assertThat(response).extracting(AreaResponse::getLayoutKey).containsExactly("vip-main", "R");
        then(eventRepository).should().selectById(1L);
        then(layoutJpaRepository).should().save(argThat(layout -> layout != null
                && layout.getSvgText().contains("data-layout-key=\"vip-main\"")
                && !layout.getSvgText().contains("script")
                && !layout.getSvgText().contains("evil.test")));
        then(repository).should().insert(argThat(area -> area != null && "VIP".equals(area.getAreaName())
                && "vip-main".equals(area.getLayoutKey())
                && area.getGrade() == SeatGrade.VIP
                && area.getPrice().equals(150000)));
        then(repository).should().insert(argThat(area -> area != null && "R".equals(area.getAreaName())
                && "R".equals(area.getLayoutKey())
                && area.getGrade() == SeatGrade.R
                && area.getPrice().equals(120000)));
    }

    @Test
    @DisplayName("DOCTYPE가 포함된 업로드는 기존 배치도를 삭제하거나 저장하기 전에 거부")
    void rejects_doctype_before_replacing_layout() {
        given(eventRepository.selectByEventGroupCode("IU_2026")).willReturn(List.of(event()));
        MockMultipartFile file = new MockMultipartFile("svgFile", "layout.svg", "image/svg+xml",
                "<!DOCTYPE svg SYSTEM 'https://evil.test/svg.dtd'><svg/>".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> areaManagementService.insertSvgByEventGroupCode("IU_2026", file, true))
                .isInstanceOf(IllegalArgumentException.class);
        Mockito.verifyNoInteractions(layoutJpaRepository, areaJpaRepository, seatJpaRepository, repository);
    }

    @Test
    @DisplayName("기존 그룹 레이아웃이 있고 force가 false면 예외 발생")
    void insert_svg_fail_when_layout_exists() {
        given(eventRepository.selectByEventGroupCode("IU_2026")).willReturn(List.of(event()));
        given(layoutJpaRepository.existsByEvent_EventId(1L)).willReturn(true);

        assertThatThrownBy(() -> areaManagementService.insertSvgByEventGroupCode("IU_2026", svgFile(), false))
                .isInstanceOf(AreaLayoutAlreadyExistsException.class);

        then(repository).should(never()).insert(any());
    }

    @Test
    @DisplayName("force가 true면 기존 그룹 레이아웃 삭제 후 SVG 등록")
    void insert_svg_with_force() {
        MockMultipartFile svgFile = svgFile();
        Event event = event();

        given(eventRepository.selectByEventGroupCode("IU_2026")).willReturn(List.of(event));
        given(layoutJpaRepository.existsByEvent_EventId(1L)).willReturn(true);
        given(eventRepository.selectById(1L)).willReturn(event);
        given(layoutJpaRepository.findByEvent_EventId(1L)).willReturn(Optional.empty());
        given(layoutJpaRepository.save(any())).willAnswer(invocation -> invocation.getArgument(0));
        given(repository.insert(any())).willReturn(area(1L, "VIP"));

        areaManagementService.insertSvgByEventGroupCode("IU_2026", svgFile, true);

        then(seatJpaRepository).should().deleteByEventEventId(1L);
        then(areaJpaRepository).should().deleteByEvent_EventId(1L);
        then(layoutJpaRepository).should().deleteByEvent_EventId(1L);
        then(repository).should(times(2)).insert(any());
    }

    @Test
    @DisplayName("이벤트 레이아웃 조회")
    void select_layout() {
        EventLayout layout = EventLayout.builder()
                .layoutId(1L)
                .event(event())
                .originalFileName("layout.svg")
                .svgText("<svg onload=\"alert(1)\"><script>alert(1)</script><rect class=\"area\"/></svg>")
                .build();

        given(layoutJpaRepository.findByEvent_EventId(1L)).willReturn(Optional.of(layout));

        EventLayoutResponse response = areaManagementService.selectLayout(1L);

        assertThat(response.getLayoutId()).isEqualTo(1L);
        assertThat(response.getSvgText()).contains("<rect", "class=\"area\"")
                .doesNotContain("onload", "script", "alert");
        then(layoutJpaRepository).should().findByEvent_EventId(1L);
    }

    @Test
    @DisplayName("이벤트 레이아웃이 없으면 null 반환")
    void select_layout_empty() {
        given(layoutJpaRepository.findByEvent_EventId(1L)).willReturn(Optional.empty());

        EventLayoutResponse response = areaManagementService.selectLayout(1L);

        assertThat(response).isNull();
        then(layoutJpaRepository).should().findByEvent_EventId(1L);
    }

    @Test
    @DisplayName("ID로 구역 조회")
    void select_by_id() {
        given(repository.selectById(1L)).willReturn(area(1L, "VIP"));

        AreaResponse response = areaManagementService.selectById(1L);

        assertThat(response.getAreaName()).isEqualTo("VIP");
        assertThat(response.getLayoutKey()).isEqualTo("VIP");
        then(repository).should().selectById(1L);
    }

    @Test
    @DisplayName("조건으로 구역 조회")
    void select_by_cond() {
        AreaCondRequest cond = AreaCondRequest.builder()
                .eventId(1L)
                .sort(List.of("areaId-desc"))
                .build();
        Page<Area> page = new PageImpl<>(List.of(area(1L, "VIP")), PageRequest.of(0, 10), 1);

        given(repository.selectByCond(argThat(request -> request.getEventId().equals(1L)), argThat(pageable ->
                pageable.getSort().getOrderFor("areaId") != null
                        && pageable.getSort().getOrderFor("areaId").isDescending()
        ))).willReturn(page);

        CustomPageResponse<AreaResponse> response = areaManagementService.selectByCond(cond);

        assertThat(response.getPage().getTotalElements()).isEqualTo(1);
        then(repository).should().selectByCond(argThat(request -> request.getEventId().equals(1L)), argThat(pageable ->
                pageable.getSort().getOrderFor("areaId") != null
                        && pageable.getSort().getOrderFor("areaId").isDescending()
        ));
    }

    @Test
    @DisplayName("구역 수정")
    void update() {
        UpdateAreaRequest info = UpdateAreaRequest.builder()
                .areaName("VIP-A")
                .layoutKey("vip-a")
                .price(160000)
                .build();

        given(areaJpaRepository.findEventIdByAreaId(1L)).willReturn(Optional.of(10L));
        given(repository.selectByIdForUpdate(1L)).willReturn(area(1L, "VIP", "vip"));
        given(repository.update(1L, info)).willReturn(area(1L, "VIP-A", "vip-a"));

        AreaResponse response = areaManagementService.update(1L, info);

        assertThat(response.getAreaName()).isEqualTo("VIP-A");
        assertThat(response.getLayoutKey()).isEqualTo("vip-a");
        then(eventLayoutGuard).should().requireEditable(List.of(10L));
        then(repository).should().selectByIdForUpdate(1L);
        then(repository).should().update(1L, info);
    }

    @Test
    @DisplayName("구역 삭제")
    void delete() {
        given(areaJpaRepository.findEventIdByAreaId(1L)).willReturn(Optional.of(10L));
        given(repository.delete(1L)).willReturn(area(1L, "VIP"));

        AreaResponse response = areaManagementService.delete(1L);

        assertThat(response.getAreaId()).isEqualTo(1L);
        then(repository).should().delete(1L);
    }

    @Test
    @DisplayName("구역 벌크 삭제")
    void delete_bulk() {
        DeleteAreaBulkRequest info = DeleteAreaBulkRequest.builder()
                .areaIds(List.of(1L, 2L))
                .build();

        given(areaJpaRepository.findEventIdByAreaId(1L)).willReturn(Optional.of(10L));
        given(areaJpaRepository.findEventIdByAreaId(2L)).willReturn(Optional.of(20L));

        areaManagementService.deleteBulk(info);

        then(eventLayoutGuard).should().requireEditable(List.of(10L, 20L));
        then(repository).should().delete(1L);
        then(repository).should().delete(2L);
    }

    @Test
    @DisplayName("구역 벌크 삭제 대상이 비어있으면 예외 발생")
    void delete_bulk_empty() {
        DeleteAreaBulkRequest info = DeleteAreaBulkRequest.builder()
                .areaIds(List.of())
                .build();

        assertThatThrownBy(() -> areaManagementService.deleteBulk(info))
                .isInstanceOf(IllegalArgumentException.class);

        then(repository).should(never()).delete(any());
    }

    private InsertAreaRequest insertRequest(String areaName) {
        return InsertAreaRequest.builder()
                .eventId(1L)
                .areaName(areaName)
                .layoutKey(areaName)
                .grade("VIP".equals(areaName) ? SeatGrade.VIP : SeatGrade.R)
                .price("VIP".equals(areaName) ? 150000 : 120000)
                .status(AreaStatus.ACTIVE)
                .build();
    }

    private Area area(Long areaId, String areaName) {
        return area(areaId, areaName, areaName);
    }

    private Area area(Long areaId, String areaName, String layoutKey) {
        return Area.builder()
                .areaId(areaId)
                .event(event())
                .areaName(areaName)
                .layoutKey(layoutKey)
                .grade("VIP".equals(areaName) || "VIP-A".equals(areaName) ? SeatGrade.VIP : SeatGrade.R)
                .price("VIP".equals(areaName) || "VIP-A".equals(areaName) ? 150000 : 120000)
                .status(AreaStatus.ACTIVE)
                .build();
    }

    private Event event() {
        return Event.builder()
                .eventId(1L)
                .title("IU Concert")
                .artistName("IU")
                .venue("KSPO Dome")
                .eventDateTime(LocalDateTime.of(2026, 9, 18, 18, 0))
                .totalSeats(1000)
                .availableSeats(1000)
                .maxTicketsPerPerson(4)
                .build();
    }

    private MockMultipartFile svgFile() {
        String svg = """
                <svg xmlns="http://www.w3.org/2000/svg">
                  <path id="area-vip-VIP" class="area vip" data-layout-key="vip-main" data-area-name="VIP" data-grade="VIP" data-price="150000"/>
                  <rect id="area-R" class="area r" data-area-name="R" data-grade="R" data-price="120000"/>
                  <path id="console" class="area console" data-area-name="CONSOLE"/>
                </svg>
                """;
        return new MockMultipartFile("svgFile", "layout.svg", "image/svg+xml", svg.getBytes());
    }
}

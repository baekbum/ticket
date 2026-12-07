package dev.bum.ticket_service.service.seat;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.ticket.seat.dto.*;
import dev.bum.common.service.ticket.seat.enums.SeatCacheWarmUpMode;
import dev.bum.common.service.ticket.seat.enums.SeatInsertMode;
import dev.bum.common.service.ticket.seat.enums.SeatRedisInspectMode;
import dev.bum.common.service.ticket.seat.vo.InsertSeatAreaConfig;
import dev.bum.common.service.ticket.seat.vo.UpdateSeatAreaConfig;
import dev.bum.ticket_service.audit.AuditLog;
import dev.bum.ticket_service.exception.area.AreaNotExistException;
import dev.bum.ticket_service.exception.seat.SeatLayoutAlreadyExistsException;
import dev.bum.ticket_service.jpa.area.Area;
import dev.bum.ticket_service.jpa.area.AreaJpaRepository;
import dev.bum.ticket_service.jpa.event.event.Event;
import dev.bum.ticket_service.jpa.event.event.EventRepository;
import dev.bum.ticket_service.jpa.seat.Seat;
import dev.bum.ticket_service.jpa.seat.SeatJpaRepository;
import dev.bum.ticket_service.jpa.seat.SeatRepository;
import dev.bum.ticket_service.service.event.event.EventLayoutGuard;

import io.micrometer.observation.annotation.Observed;

import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class SeatManagementService {

    // 좌석 데이터를 조회하고 저장하는 레포지토리.
    private final SeatRepository repository;
    private final SeatJpaRepository seatJpaRepository;
    // 공연 데이터를 조회하고 저장하는 레포지토리.
    private final EventRepository eventRepository;
    // 좌석 구역 데이터를 조회하고 저장하는 레포지토리.
    private final AreaJpaRepository areaJpaRepository;
    // 좌석 캐시 업무 처리를 담당하는 서비스.
    private final SeatCacheService seatCacheService;
    private final EventLayoutGuard eventLayoutGuard;

    /**
     * 좌석 정보 등록 메서드
     * @param info
     */
    @AuditLog(action = "SEAT_CREATE", targetType = "SEAT")
    public void insert(InsertSeatRequest info) {

        SeatInsertTarget target = resolveSingleTarget(info);
        SeatInsertMode mode = resolveMode(info.getMode());

        requireInsertTargetsEditable(List.of(target), mode);
        validateExistingSeats(List.of(target), mode);
        deleteExistingSeatsIfNeeded(List.of(target), mode);
        insertSeats(info, mode);
    }

    /**
     * 같은 이벤트 그룹의 모든 회차에 동일한 좌석 구조를 생성한다.
     */
    @AuditLog(action = "SEAT_CREATE_GROUP", targetType = "SEAT")
    public void insertByEventGroupCode(InsertSeatGroupRequest info) {

        SeatInsertMode mode = resolveMode(info.getMode());
        List<Event> events = eventRepository.selectByEventGroupCode(info.getEventGroupCode());
        List<SeatInsertTarget> targets = events.stream()
                .map(event -> resolveGroupTarget(event, info.getAreaLayoutKey()))
                .toList();

        requireInsertTargetsEditable(targets, mode);
        validateExistingSeats(targets, mode);
        deleteExistingSeatsIfNeeded(targets, mode);

        for (SeatInsertTarget target : targets) {
            InsertSeatRequest request = InsertSeatRequest.builder()
                    .eventId(target.eventId)
                    .areaId(target.areaId)
                    .mode(mode)
                    .insertSeatAreaConfigs(info.getInsertSeatAreaConfigs())
                    .build();

            insertSeats(request, mode);
        }
    }

    /**
     * Redis를 이용한 다중 좌석 선점 메서드
     * @param request
     */
    @AuditLog(action = "SEAT_OCCUPY", targetType = "SEAT")
    @Observed(name = "ticket.seat.occupy", contextualName = "ticket seat occupy")
    public SeatOccupyResponse occupySeat(SeatOccupyRequest request) {

        return seatCacheService.occupySeat(request);
    }

    /**
     * ID를 통해 좌석 정보 조회 메서드
     * @param id
     * @return
     */
    @Transactional(readOnly = true)
    public SeatResponse selectById(Long id) {

        log.info("[SELECT] SeatId : {}", id);
        return repository.selectById(id).toDto();
    }

    /**
     * 조건을 통해 좌석 정보 조회 메서드
     * @param cond
     * @return
     */
    @Transactional(readOnly = true)
    public CustomPageResponse<SeatResponse> selectByCond(SeatCondRequest cond) {

        log.info("[SELECT] cond : {}", cond.toString());
        Pageable pageable = PageRequest.of(cond.getPage(), cond.getSize(), makeSortInfo(cond.getSort()));

        Page<SeatResponse> seatPage = repository.selectByCond(cond, pageable).map(Seat::toDto);

        return CustomPageResponse.of(
                seatPage.getContent(),
                seatPage.getSize(),
                seatPage.getNumber(),
                seatPage.getTotalElements(),
                seatPage.getTotalPages()
        );
    }

    /**
     * 조건에 맞는 좌석을 조회하고 캐시 점유 상태를 반영한다.
     */
    @Transactional(readOnly = true)
    public CustomPageResponse<SeatResponse> selectByCondWithCacheStatus(SeatCondRequest cond) {

        log.info("[SELECT-TEST] cond : {}", cond.toString());
        Pageable pageable = PageRequest.of(cond.getPage(), cond.getSize(), makeSortInfo(cond.getSort()));

        Page<SeatResponse> seatPage = repository.selectByCond(cond, pageable)
                .map(Seat::toDto)
                .map(seatCacheService::applyCachedStatus);

        return CustomPageResponse.of(
                seatPage.getContent(),
                seatPage.getSize(),
                seatPage.getNumber(),
                seatPage.getTotalElements(),
                seatPage.getTotalPages()
        );
    }

    /**
     * 공연의 좌석 캐시와 잠금 상태를 점검한다.
     */
    @Transactional(readOnly = true)
    public SeatRedisInspectResponse inspectEventSeatCache(
            Long eventId,
            String zone,
            Integer row,
            Integer col,
            int limit,
            SeatRedisInspectMode mode
    ) {

        return seatCacheService.inspectEventSeatCache(eventId, zone, row, col, limit, mode);
    }

    @Transactional(readOnly = true)
    public SeatReadinessResponse inspectEventReadiness(Long eventId) {
        eventRepository.selectById(eventId);
        List<SeatJpaRepository.SeatCoordinates> seats = seatJpaRepository.findCoordinatesByEventId(eventId);
        Map<Long, Long> seatsByArea = new HashMap<>();
        for (SeatJpaRepository.SeatCoordinates seat : seats) {
            seatsByArea.merge(seat.getAreaId(), 1L, Long::sum);
        }
        List<SeatReadinessResponse.Area> areas = areaJpaRepository.findByEvent_EventIdIn(List.of(eventId)).stream()
                .sorted(Comparator.comparing(Area::getAreaId))
                .map(area -> SeatReadinessResponse.Area.builder()
                        .areaId(area.getAreaId())
                        .areaName(area.getAreaName())
                        .layoutKey(area.getLayoutKey())
                        .status(area.getStatus())
                        .seatCount(seatsByArea.getOrDefault(area.getAreaId(), 0L))
                        .build())
                .toList();
        int assignedSeats = (int) areas.stream().mapToLong(SeatReadinessResponse.Area::seatCount).sum();
        return new SeatReadinessResponse(seats.size(), seats.size() - assignedSeats, areas,
                seatCacheService.inspectCacheCoverage(eventId, seats));
    }

    /**
     * 좌석 정보 수정 메서드
     * @param info
     */
    @AuditLog(action = "SEAT_UPDATE", targetType = "SEAT")
    public void update(UpdateSeatRequest info) {

        log.info("[UPDATE] {}", info.toString());
        requireSeatsEditable(info.getUpdateSeatAreaConfigs().stream().map(UpdateSeatAreaConfig::getId).toList());
        repository.update(info);
    }

    /**
     * 단일 좌석을 특정 사용자로 Redis 테스트 선점 처리하는 메서드
     * @param seatId
     * @param userId
     * @return
     */
    @AuditLog(action = "SEAT_LOCK", targetType = "SEAT")
    public String lockSeatCacheForUser(Long seatId, String userId) {

        return seatCacheService.lockSeatCacheForUser(seatId, userId);
    }

    /**
     * 단일 좌석 Redis 테스트 선점을 해제하는 메서드
     * @param seatId
     * @return
     */
    @AuditLog(action = "SEAT_UNLOCK", targetType = "SEAT")
    public String unlockSeatCache(Long seatId) {

        return seatCacheService.unlockSeatCache(seatId);
    }

    /**
     * 공연의 좌석 캐시 잠금을 해제한다.
     */
    @AuditLog(action = "SEAT_UNLOCK_EVENT", targetType = "SEAT")
    public String unlockEventSeatCache(Long eventId) {

        return seatCacheService.unlockEventSeatCache(eventId);
    }

    /**
     * 좌석 정보 삭제 메서드
     * @param id
     */
    @AuditLog(action = "SEAT_DELETE", targetType = "SEAT")
    public void delete(Long id) {

        log.info("[DELETE] SeatId : {}", id);
        requireSeatsEditable(List.of(id));
        repository.delete(id);
    }

    /**
     * 선택한 좌석 일괄 삭제 메서드
     * @param info
     */
    @AuditLog(action = "SEAT_DELETE_BULK", targetType = "SEAT")
    public void deleteBySeatIdList(DeleteSeatRequest info) {

        if (!info.getSeatIdList().isEmpty()) {
            log.info("[DELETE] {}", info);
            requireSeatsEditable(info.getSeatIdList());
            repository.deleteByIdList(info.getSeatIdList());
        }
    }

    /**
     * 구역 기준 좌석 삭제 메서드
     * @param areaId
     */
    @AuditLog(action = "SEAT_DELETE_BY_AREA", targetType = "SEAT")
    public void deleteByAreaId(Long areaId) {

        log.info("[DELETE] AreaId : {}", areaId);
        List<Long> eventIds = new ArrayList<>(seatJpaRepository.findEventIdsByAreaIds(List.of(areaId)));
        areaJpaRepository.findEventIdByAreaId(areaId).ifPresent(eventIds::add);
        eventLayoutGuard.requireEditable(eventIds);
        repository.deleteByAreaId(areaId);
    }

    /**
     * 공연 단위 좌석 캐시를 Redis에서 삭제하는 메서드
     * @param eventId
     * @return
     */
    @Observed(name = "ticket.seat-cache.delete-event", contextualName = "ticket seat cache delete event")
    public String deleteEventSeatsFromCache(Long eventId) {

        return seatCacheService.deleteEventSeatsFromCache(eventId);
    }

    /**
     * 구역 단위 좌석 캐시를 Redis에서 삭제하는 메서드
     * @param areaId
     * @return
     */
    @Observed(name = "ticket.seat-cache.delete-area", contextualName = "ticket seat cache delete area")
    public String deleteAreaSeatsFromCache(Long areaId) {

        return seatCacheService.deleteAreaSeatsFromCache(areaId);
    }

    /**
     * 단일 처리 대상을 결정한다.
     */
    private SeatInsertTarget resolveSingleTarget(InsertSeatRequest info) {

        Area area = info.getAreaId() != null
                ? areaJpaRepository.findById(info.getAreaId())
                .orElseThrow(() -> new AreaNotExistException("해당 구역 정보는 존재하지 않습니다."))
                : null;

        if (area != null && !area.getEvent().getEventId().equals(info.getEventId())) {
            throw new IllegalArgumentException("요청한 구역이 해당 회차에 속하지 않습니다.");
        }

        return SeatInsertTarget.builder()
                .eventId(info.getEventId())
                .areaId(info.getAreaId())
                .areaName(area != null ? area.getAreaName() : "전체")
                .build();
    }

    private void requireInsertTargetsEditable(List<SeatInsertTarget> targets, SeatInsertMode mode) {

        List<Long> eventIds = new ArrayList<>(targets.stream().map(target -> target.eventId).toList());
        if (mode == SeatInsertMode.REPLACE) {
            List<Long> areaIds = targets.stream()
                    .map(target -> target.areaId)
                    .filter(Objects::nonNull)
                    .toList();
            if (!areaIds.isEmpty()) {
                eventIds.addAll(seatJpaRepository.findEventIdsByAreaIds(areaIds));
            }
        }
        eventLayoutGuard.requireEditable(eventIds);
    }

    private void requireSeatsEditable(List<Long> seatIds) {

        if (!seatIds.isEmpty()) {
            eventLayoutGuard.requireEditable(seatJpaRepository.findEventIdsBySeatIds(seatIds));
        }
    }

    /**
     * 묶음 처리 대상을 결정한다.
     */
    private SeatInsertTarget resolveGroupTarget(Event event, String areaLayoutKey) {

        Area area = areaJpaRepository.findByEvent_EventIdAndLayoutKey(event.getEventId(), areaLayoutKey)
                .orElseThrow(() -> new AreaNotExistException("같은 구역 배치 키를 가진 구역 정보가 존재하지 않습니다."));

        return SeatInsertTarget.builder()
                .eventId(event.getEventId())
                .areaId(area.getAreaId())
                .areaName(area.getAreaName())
                .build();
    }

    /**
     * 기존 좌석과 요청한 구역 설정을 검증한다.
     */
    private void validateExistingSeats(List<SeatInsertTarget> targets, SeatInsertMode mode) {

        if (mode != SeatInsertMode.FAIL_IF_EXISTS) return;

        targets.stream()
                .filter(target -> target.areaId != null)
                .filter(target -> seatCountByAreaId(target.areaId) > 0)
                .findFirst()
                .ifPresent(target -> {
                    throw new SeatLayoutAlreadyExistsException(
                            target.eventId + "번 이벤트의 [" + target.areaName + "] 구역에는 이미 좌석이 존재합니다."
                    );
                });
    }

    /**
     * 좌석 재구성이 필요한 경우 기존 좌석을 삭제한다.
     */
    private void deleteExistingSeatsIfNeeded(List<SeatInsertTarget> targets, SeatInsertMode mode) {

        if (mode != SeatInsertMode.REPLACE) return;

        targets.stream()
                .filter(target -> target.areaId != null)
                .forEach(target -> repository.deleteByAreaId(target.areaId));
    }

    /**
     * 구역 식별자별 좌석 수를 집계한다.
     */
    private long seatCountByAreaId(Long areaId) {

        return repository.countByAreaId(areaId);
    }

    /**
     * 구역별 설정에 따라 좌석을 생성하고 저장한다.
     */
    private void insertSeats(InsertSeatRequest info, SeatInsertMode mode) {

        if (!info.getInsertSeatAreaConfigs().isEmpty()) {
            for (InsertSeatAreaConfig config : info.getInsertSeatAreaConfigs()) {
                log.info("[INSERT] EventId : {}, Zone : {}, Rows : {}, Cols : {}, Price : {}, Grade : {}",
                        info.getEventId(),
                        config.getZone(),
                        config.getRows(),
                        config.getCols(),
                        config.getPrice(),
                        config.getGrade()
                );
            }
        }

        if (mode == SeatInsertMode.APPEND || info.getAreaId() != null) {
            repository.insertAppend(info);
        } else {
            repository.insert(info);
        }
    }

    /**
     * 요청에 적용할 처리 모드를 결정한다.
     */
    private SeatInsertMode resolveMode(SeatInsertMode mode) {

        return mode != null ? mode : SeatInsertMode.FAIL_IF_EXISTS;
    }

    /**
     * 공연 단위 좌석 정보를 Redis에 적재하는 메서드
     * @param eventId
     * @param mode
     * @return
     */
    @Observed(name = "ticket.seat-cache.warm-up-event", contextualName = "ticket seat cache warm up event")
    public String warmUpEventSeatsToCache(Long eventId, SeatCacheWarmUpMode mode) {

        return seatCacheService.warmUpEventSeatsToCache(eventId, mode);
    }

    /**
     * 구역 단위 좌석 정보를 Redis에 적재하는 메서드
     * @param areaId
     * @param mode
     * @return
     */
    @Observed(name = "ticket.seat-cache.warm-up-area", contextualName = "ticket seat cache warm up area")
    public String warmUpAreaSeatsToCache(Long areaId, SeatCacheWarmUpMode mode) {

        return seatCacheService.warmUpAreaSeatsToCache(areaId, mode);
    }

    /**
     * 검색 조건에서 sort 옵션을 처리하기 위한 메서드
     * @param sorts
     * @return
     */
    private Sort makeSortInfo(List<String> sorts) {

        Sort sort = Sort.unsorted();
        if (sorts != null && !sorts.isEmpty()) {
            List<Sort.Order> orders = new ArrayList<>();

            for (String infoStr : sorts) {
                String[] infos = infoStr.split("-");

                if (infos.length == 2) {
                    String field = infos[0];
                    String direction = infos[1];
                    orders.add(new Sort.Order(Sort.Direction.fromString(direction), field));
                }
            }
            sort = Sort.by(orders);
        }

        return sort;
    }

    @Builder
    private static class SeatInsertTarget {

        // 공연 식별자.
        private Long eventId;
        // 좌석 구역 식별자.
        private Long areaId;
        // 좌석 구역 이름.
        private String areaName;
    }
}

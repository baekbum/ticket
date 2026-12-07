package dev.bum.audit_service.ticketing.explanation.service;

import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogEntity;
import dev.bum.audit_service.ticketing.explanation.client.TicketingExplanationReservationClient;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationRepository;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationSanctionRepository;
import dev.bum.common.feign.dto.CustomPageResponse.PageMetadata;
import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.ticket.reservation.dto.ReservationCondRequest;
import dev.bum.common.service.ticket.reservation.dto.ReservationResponse;
import dev.bum.common.service.ticket.reservation.enums.ReservationStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.*;

@Service
@RequiredArgsConstructor
public class TicketingExplanationCancellationTargetService {

    private static final Set<String> SELECTABLE_STATUS = Set.of(
            ReservationStatus.PENDING_PAYMENT.name(), ReservationStatus.PAID.name(),
            ReservationStatus.PARTIALLY_CANCELLED.name());

    private final TicketingExplanationRepository explanations;
    private final TicketingExplanationSanctionRepository sanctions;
    private final TicketingExplanationReservationClient reservations;

    public CustomPageResponse<ReservationCandidate> candidates(long id, int page, int size, String authorization) {

        TicketingDetectionLogEntity detection = rejectedCase(id).getDetectionLog();

        if ((long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "조회할 페이지 번호가 범위를 벗어났습니다.");
        }

        ReservationCondRequest condition = ReservationCondRequest.builder()
                .eventId(detection.getEventId())
                .userId(detection.getUserId())
                .page(page)
                .size(size)
                .sort(List.of("reservedAt-desc", "reservationId-desc"))
                .build();

        CustomPageResponse<ReservationResponse> result = reservations.search(condition, authorization);

        if (result.getContent() == null || result.getPage() == null
                || result.getContent().stream().anyMatch(item -> !matches(detection, item))) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "소명 건과 일치하는 예매 목록을 확인할 수 없습니다.");
        }

        PageMetadata metadata = result.getPage();

        return CustomPageResponse.of(
                result.getContent().stream().map(this::candidate).toList(),
                metadata.getSize(),
                metadata.getNumber(),
                metadata.getTotalElements(),
                metadata.getTotalPages()
        );
    }

    @Transactional
    public CancellationTarget select(long id, String actor, SelectCancellationTarget request, String authorization) {

        TicketingExplanationEntity explanation = requireRejected(explanations.findLockedById(id).orElseThrow(this::notFound));
        CancellationTarget current = explanation.toCancellationTarget();

        if (current != null && current.reservationId() == request.reservationId()) return current;

        if (sanctions.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "제재를 시작한 예매는 변경할 수 없습니다.");
        }

        long expected = request.expectedReservationId() == null ? 0 : request.expectedReservationId();

        if (expected != (current == null ? 0 : current.reservationId())) throw selectionChanged();

        ReservationResponse reservation = reservations.find(request.reservationId(), authorization);
        if (reservation.getReservationId() != request.reservationId() || !matches(explanation.getDetectionLog(), reservation)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "소명 건과 예매의 사용자 또는 공연 회차가 일치하지 않습니다.");
        }

        if (!selectable(reservation)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "현재 상태의 예매는 취소 대상으로 지정할 수 없습니다.");
        }

        explanation.selectCancellationTarget(request.reservationId(), actor, Instant.now());

        return explanation.toCancellationTarget();
    }

    private TicketingExplanationEntity rejectedCase(long id) {

        return requireRejected(explanations.findById(id).orElseThrow(this::notFound));
    }

    private TicketingExplanationEntity requireRejected(TicketingExplanationEntity explanation) {

        if (explanation.getStatus() != Status.VIOLATION_CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "반려된 소명 건에서만 취소 대상 예매를 지정할 수 있습니다.");
        }

        return explanation;
    }

    private ResponseStatusException notFound() {

        return new ResponseStatusException(HttpStatus.NOT_FOUND, "소명 건을 찾을 수 없습니다.");
    }

    private boolean matches(TicketingDetectionLogEntity detection, ReservationResponse reservation) {

        return reservation != null && reservation.getEventId() == detection.getEventId()
                && detection.getUserId().equals(reservation.getUserId());
    }

    private boolean selectable(ReservationResponse reservation) {

        return reservation.getStatus() != null && SELECTABLE_STATUS.contains(reservation.getStatus());
    }

    private ReservationCandidate candidate(ReservationResponse reservation) {

        return ReservationCandidate.builder()
                .reservationId(reservation.getReservationId())
                .orderId(reservation.getOrderId())
                .eventTitle(reservation.getEventTitle())
                .reservedDate(reservation.getReservedDate())
                .ticketCount(reservation.getTicketCount())
                .status(reservation.getStatus())
                .selectable(selectable(reservation))
                .build();
    }

    private ResponseStatusException selectionChanged() {

        return new ResponseStatusException(HttpStatus.CONFLICT, "다른 관리자가 취소 대상을 변경했습니다. 다시 조회해주세요.");
    }
}

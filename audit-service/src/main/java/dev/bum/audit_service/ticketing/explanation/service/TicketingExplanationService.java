package dev.bum.audit_service.ticketing.explanation.service;

import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogEntity;
import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogJpaRepository;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationRepository;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationSanctionEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationSanctionRepository;
import dev.bum.audit_service.ticketing.explanation.repository.TicketingExplanationDetailsRepository;
import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.kafka.event.InAppNotificationEvent;
import dev.bum.common.notification.outbox.NotificationOutboxService;
import dev.bum.common.service.ticket.notification.InAppNotificationType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.*;

@Service
@RequiredArgsConstructor
public class TicketingExplanationService {

    private final TicketingExplanationRepository explanations;
    private final TicketingExplanationSanctionRepository sanctions;
    private final TicketingExplanationDetailsRepository details;
    private final TicketingDetectionLogJpaRepository detections;
    private final NotificationOutboxService notificationOutbox;

    @Transactional
    public Case openFromDetection(long logId, String actor, Note request) {

        TicketingDetectionLogEntity detection = detections.findLockedById(logId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "티켓팅 탐지 로그를 찾을 수 없습니다."));

        if (detection.getEventId() <= 0 || Boolean.TRUE.equals(detection.getEvidence().get("test"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "테스트 탐지 로그는 소명 건에 연결할 수 없습니다.");
        }

        TicketingExplanationEntity explanation = explanations.findByDetectionLogId(logId)
                .orElseGet(() -> explanations.save(TicketingExplanationEntity.builder()
                        .detectionLog(detection)
                        .build()));

        if (explanation.getStatus() == Status.PENDING_REVIEW) {
            String note = request != null && StringUtils.hasText(request.note()) ? request.note().strip() : null;
            transition(explanation, Action.REQUEST, Status.EXPLANATION_REQUESTED, actor, note);
        }

        return explanation.toCase();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CustomPageResponse<Case> list(Long eventId, String userId, Status status, int page, int size) {

        return response(explanations.findAll((root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();

            if (eventId != null) conditions.add(cb.equal(root.get("detectionLog").get("eventId"), eventId));

            if (StringUtils.hasText(userId)) conditions.add(cb.equal(root.get("detectionLog").get("userId"), userId.strip()));

            if (status != null) conditions.add(cb.equal(root.get("status"), status));

            return cb.and(conditions.toArray(Predicate[]::new));
        }, pageRequest(page, size, "id")).map(TicketingExplanationEntity::toCase));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CustomPageResponse<MyCase> listMine(String userId, int page, int size) {

        requireUser(userId);

        return response(explanations.findAll((root, query, cb) -> cb.and(
                cb.equal(root.get("detectionLog").get("userId"), userId),
                cb.isNotNull(root.get("explanationRequestedAt"))
        ), pageRequest(page, size, "explanationRequestedAt", "id")).map(TicketingExplanationEntity::toMyCase));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail detail(long id) {

        TicketingExplanationEntity explanation = explanations.findById(id).orElseThrow(this::notFound);

        return Detail.builder()
                .explanation(explanation.toCase())
                .history(details.history(id))
                .submissions(details.submissions(id))
                .cancellationTarget(explanation.toCancellationTarget())
                .sanction(sanctions.findById(id).map(TicketingExplanationSanctionEntity::toResult).orElse(null))
                .build();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MyDetail detailMine(long id, String userId) {

        TicketingExplanationEntity explanation = findMine(id, userId);

        return new MyDetail(
                explanation.toMyCase(),
                details.history(id).stream().map(History::toPublicHistory).toList(),
                details.submissions(id),
                sanctions.findById(id).map(TicketingExplanationSanctionEntity::getReservationId).orElse(null)
        );
    }

    @Transactional
    public MyCase submit(long id, String userId, SubmissionRequest request, List<MultipartFile> files) {

        requireUser(userId);

        TicketingExplanationEntity current = explanations.findOwnedForUpdate(id, userId).orElseThrow(this::notFound);

        requireState(current.getCurrentRound() == request.round()
                && (current.getStatus() == Status.EXPLANATION_REQUESTED || current.getStatus() == Status.REEXPLANATION_REQUESTED));

        details.submit(
                current,
                request.body().strip(),
                TicketingExplanationAttachments.validate(files)
        );
        transition(current, Action.SUBMIT, Status.EXPLANATION_SUBMITTED, userId, null);

        return current.toMyCase();
    }

    @Transactional
    public Case review(long id, String actor, Review review) {

        TicketingExplanationEntity current = explanations.findLockedById(id).orElseThrow(this::notFound);

        requireState(current.getCurrentRound() == review.round() && current.getStatus() == Status.EXPLANATION_SUBMITTED);

        String note = StringUtils.hasText(review.note()) ? review.note().strip() : null;

        if (review.decision() != Decision.ACCEPT && note == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "재소명이나 반려에는 사유가 필요합니다.");
        }

        switch (review.decision()) {
            case ACCEPT -> transition(current, Action.ACCEPT, Status.EXPLANATION_ACCEPTED, actor, note);
            case REQUEST_AGAIN -> transition(current, Action.REQUEST_AGAIN, Status.REEXPLANATION_REQUESTED, actor, note);
            case REJECT -> transition(current, Action.REJECT, Status.VIOLATION_CONFIRMED, actor, note);
        }

        return current.toCase();
    }

    @Transactional(readOnly = true)
    public AttachmentFile attachment(long caseId, long attachmentId) {

        return details.attachment(caseId, attachmentId).orElseThrow(this::notFound);
    }

    @Transactional(readOnly = true)
    public AttachmentFile attachmentMine(long caseId, long attachmentId, String userId) {

        findMine(caseId, userId);

        return details.attachment(caseId, attachmentId).orElseThrow(this::notFound);
    }

    private void transition(TicketingExplanationEntity explanation, Action action, Status status, String actor, String note) {

        Instant now = Instant.now();
        explanation.transition(action, status, actor, note, now);
        details.record(explanation, action, actor, note);
        if (action == Action.REQUEST || action == Action.REQUEST_AGAIN) {
            notificationOutbox.enqueue(InAppNotificationEvent.builder()
                    .type(action == Action.REQUEST ? InAppNotificationType.EXPLANATION_REQUESTED
                            : InAppNotificationType.REEXPLANATION_REQUESTED)
                    .recipientUserId(explanation.getDetectionLog().getUserId())
                    .sourceId(explanation.getId())
                    .requestRound(explanation.getCurrentRound())
                    .requestedAt(now)
                    .build());
        }
    }

    private TicketingExplanationEntity findMine(long id, String userId) {

        requireUser(userId);

        return explanations.findByIdAndDetectionLogUserIdAndExplanationRequestedAtIsNotNull(id, userId).orElseThrow(this::notFound);
    }

    private PageRequest pageRequest(int page, int size, String... sort) {

        if ((long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "조회할 페이지 번호가 범위를 벗어났습니다.");
        }

        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, sort));
    }

    private <T> CustomPageResponse<T> response(Page<T> result) {

        return CustomPageResponse.of(
                result.getContent(),
                result.getSize(),
                result.getNumber(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    private ResponseStatusException notFound() {

        return new ResponseStatusException(HttpStatus.NOT_FOUND, "소명 건 또는 첨부 파일을 찾을 수 없습니다.");
    }

    private void requireState(boolean allowed) {

        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "소명 상태 또는 제출 회차가 변경되었습니다.");
        }
    }

    private void requireUser(String userId) {

        if (!StringUtils.hasText(userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "사용자 인증이 필요합니다.");
        }
    }
}

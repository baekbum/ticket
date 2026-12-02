package dev.bum.audit_service.ticketing.explanation.jpa;

import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.*;
import lombok.Builder;

@Getter
@Entity
@Table(name = "ticketing_explanation")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TicketingExplanationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "detection_log_id", nullable = false, unique = true, updatable = false)
    private TicketingDetectionLogEntity detectionLog;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Status status = Status.PENDING_REVIEW;

    private Instant explanationRequestedAt;

    @Column(length = 50)
    private String reviewedBy;

    private Instant reviewedAt;

    @Column(columnDefinition = "text")
    private String reviewNote;

    @Column(nullable = false)
    private int currentRound;

    private Long cancellationReservationId;

    @Column(length = 50)
    private String cancellationTargetSelectedBy;

    private Instant cancellationTargetSelectedAt;

    @Builder
    public TicketingExplanationEntity(TicketingDetectionLogEntity detectionLog) {

        this.detectionLog = detectionLog;
    }

    public void transition(Action action, Status next, String actor, String note, Instant now) {

        status = next;

        if (action == Action.REQUEST || action == Action.REQUEST_AGAIN) {
            currentRound++;
            explanationRequestedAt = now;
        }

        if (action == Action.REQUEST_AGAIN || action == Action.ACCEPT || action == Action.REJECT) {
            reviewedBy = actor;
            reviewedAt = now;
            reviewNote = note;
        }
    }

    public Case toCase() {

        return Case.builder()
                .id(id)
                .detectionLogId(detectionLog.getId())
                .eventId(detectionLog.getEventId())
                .userId(detectionLog.getUserId())
                .detectionType(detectionLog.getDetectionType())
                .detectedAt(detectionLog.getOccurredAt())
                .status(status)
                .explanationRequestedAt(explanationRequestedAt)
                .currentRound(currentRound)
                .reviewedBy(reviewedBy)
                .reviewedAt(reviewedAt)
                .reviewNote(reviewNote)
                .build();
    }

    public MyCase toMyCase() {

        return MyCase.builder()
                .id(id)
                .eventId(detectionLog.getEventId())
                .detectionType(detectionLog.getDetectionType())
                .detectedAt(detectionLog.getOccurredAt())
                .status(status)
                .explanationRequestedAt(explanationRequestedAt)
                .currentRound(currentRound)
                .build();
    }

    public CancellationTarget toCancellationTarget() {

        return cancellationReservationId == null ? null
                : new CancellationTarget(cancellationReservationId, cancellationTargetSelectedBy, cancellationTargetSelectedAt);
    }

    // 관리자가 확인한 예매와 지정 이력을 기록한다.
    public void selectCancellationTarget(long reservationId, String actor, Instant selectedAt) {

        cancellationReservationId = reservationId;
        cancellationTargetSelectedBy = actor;
        cancellationTargetSelectedAt = selectedAt;
    }
}

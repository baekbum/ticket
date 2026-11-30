package dev.bum.audit_service.ticketing.explanation.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanationSanction.*;

@Entity
@Table(name = "ticketing_explanation_sanction")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TicketingExplanationSanctionEntity {

    // 소명 건 식별자. 소명 건당 제재는 하나다.
    @Id
    @Column(name = "case_id")
    private Long caseId;

    // 제재의 근거가 된 소명 건.
    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "case_id")
    private TicketingExplanationEntity explanation;

    // 최초 실행 시 고정한 예매 식별자.
    @Column(nullable = false)
    private long reservationId;

    // 이전 제재 테이블의 action 컬럼과 호환한다.
    @Column(name = "action", nullable = false, length = 30, updatable = false)
    private String legacyAction = "CANCEL_RESERVATION";

    // 관리자가 지정한 정지 종료일.
    private LocalDate suspendUntil;

    // 취소를 요청한 관리자 ID.
    @Column(nullable = false, length = 50)
    private String requestedBy;

    // 취소 요청 접수 시각.
    @Column(nullable = false)
    private Instant requestedAt;

    // 전체 예매 취소가 확인된 시각.
    private Instant cancellationCompletedAt;

    // 계정 정지가 확인된 시각.
    private Instant suspensionCompletedAt;

    // 취소 실패 안내와 이전 방식으로 저장한 실패 안내.
    @Column(length = 300)
    private String lastFailure;

    // 계정 정지를 별도로 요청한 관리자 ID.
    @Column(length = 50)
    private String suspensionRequestedBy;

    // 계정 정지 요청 접수 시각.
    private Instant suspensionRequestedAt;

    // 계정 정지 실패 안내.
    @Column(length = 300)
    private String suspensionFailure;

    // 취소할 예매를 고정하고 접수 시각을 기록한다.
    public TicketingExplanationSanctionEntity(TicketingExplanationEntity explanation, long reservationId, String actor) {

        this.explanation = explanation;
        this.reservationId = reservationId;
        requestedBy = actor;
        requestedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    // 취소 완료 시각을 저장하고 해당 단계의 실패 메시지를 지운다.
    public void cancellationCompleted() {

        cancellationCompletedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        lastFailure = null;
    }

    // 정지 완료 시각을 저장하고 해당 단계의 실패 메시지를 지운다.
    public void suspensionCompleted() {

        suspensionCompletedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        suspensionFailure = null;
    }

    // 취소 실패를 기록한다.
    public void recordCancellationFailure(String message) {

        lastFailure = message;
    }

    // 계정 정지 요청과 종료일을 별도로 기록한다.
    public void requestSuspension(String actor, LocalDate until) {

        suspendUntil = until;
        suspensionRequestedBy = actor;
        suspensionRequestedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    // 계정 정지 실패를 기록한다.
    public void recordSuspensionFailure(String message) {

        suspensionFailure = message;
    }

    // 환불 계좌를 제외한 관리자 표시용 제재 정보를 반환한다.
    public Result toResult() {

        boolean cancelled = cancellationCompletedAt != null;
        boolean legacyCompletedSuspension = suspensionRequestedAt == null && suspensionCompletedAt != null;

        return new Result(
                reservationId,
                requestedBy,
                requestedAt,
                cancellationCompletedAt,
                cancelled ? null : lastFailure,
                suspendUntil,
                legacyCompletedSuspension ? requestedBy : suspensionRequestedBy,
                legacyCompletedSuspension ? requestedAt : suspensionRequestedAt,
                suspensionCompletedAt,
                cancelled && suspensionRequestedAt == null ? lastFailure : suspensionFailure
        );
    }
}

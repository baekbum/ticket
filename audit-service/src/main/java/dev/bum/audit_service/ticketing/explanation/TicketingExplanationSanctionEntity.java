package dev.bum.audit_service.ticketing.explanation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

import static dev.bum.audit_service.ticketing.explanation.TicketingExplanationSanction.*;

@Entity
@Table(name = "ticketing_explanation_sanction")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class TicketingExplanationSanctionEntity {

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

    // 관리자가 실행할 제재 조치.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Action action;

    // 관리자가 지정한 정지 종료일.
    private LocalDate suspendUntil;

    // 최초 실행을 요청한 관리자 ID.
    @Column(nullable = false, length = 50)
    private String requestedBy;

    // 최초 요청 접수 시각.
    @Column(nullable = false)
    private Instant requestedAt;

    // 전체 예매 취소가 확인된 시각.
    private Instant cancellationCompletedAt;

    // 계정 정지가 확인된 시각.
    private Instant suspensionCompletedAt;

    // 최근 실패 단계의 표시용 메시지.
    @Column(length = 300)
    private String lastFailure;

    // 실행 요청을 고정하고 접수 시각을 기록한다.
    TicketingExplanationSanctionEntity(TicketingExplanationEntity explanation, Execute request, String actor) {

        this.explanation = explanation;
        reservationId = request.reservationId();
        action = request.action();
        suspendUntil = request.suspendUntil();
        requestedBy = actor;
        requestedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    // 취소 완료 시각을 저장하고 해당 단계의 실패 메시지를 지운다.
    void cancellationCompleted() {

        cancellationCompletedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        lastFailure = null;
    }

    // 정지 완료 시각을 저장하고 해당 단계의 실패 메시지를 지운다.
    void suspensionCompleted() {

        suspensionCompletedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        lastFailure = null;
    }

    // 미완료 단계의 실패를 기록한다.
    void recordFailure(String message) {

        lastFailure = message;
    }

    // 환불 계좌를 제외한 관리자 표시용 제재 정보를 반환한다.
    Result toResult() {

        return new Result(reservationId, action, suspendUntil, requestedBy, requestedAt,
                cancellationCompletedAt, suspensionCompletedAt, lastFailure);
    }
}

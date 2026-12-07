package dev.bum.audit_service.ticketing.explanation.jpa;

import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogEntity;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Action;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SourceType;

import java.time.Instant;

@Entity
@Table(name = "ticketing_explanation_history")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TicketingExplanationHistoryEntity {

    // 이력 식별자.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 이력을 남긴 소명 건.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "case_id", nullable = false)
    private TicketingExplanationEntity explanation;

    // 조치가 적용된 소명 회차.
    @Column(name = "round_number", nullable = false)
    private int roundNumber;

    // 요청, 제출, 검토에 해당하는 조치.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Action action;

    // 조치를 수행한 계정 ID.
    @Column(nullable = false, length = 50)
    private String actorId;

    // 사용자 안내 또는 검토 사유.
    @Column(columnDefinition = "text")
    private String note;

    // 최초 요청과 재소명 요청의 근거가 된 탐지 로그.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "detection_log_id")
    private TicketingDetectionLogEntity detectionLog;

    // 데이터베이스에서 기록한 이력 생성 시각.
    @Column(nullable = false, updatable = false)
    @ColumnDefault("CURRENT_TIMESTAMP")
    @CreationTimestamp(source = SourceType.DB)
    private Instant createdAt;

    // 조치 당시의 회차와 필요한 탐지 근거를 이력에 기록한다.
    private TicketingExplanationHistoryEntity(
            TicketingExplanationEntity explanation,
            Action action,
            String actorId,
            String note
    ) {

        this.explanation = explanation;
        roundNumber = explanation.getCurrentRound();
        this.action = action;
        this.actorId = actorId;
        this.note = note;

        if (action == Action.REQUEST || action == Action.REQUEST_AGAIN) {
            detectionLog = explanation.getDetectionLog();
        }
    }

    // 소명 처리 이력을 기록한다.
    public static TicketingExplanationHistoryEntity record(
            TicketingExplanationEntity explanation,
            Action action,
            String actorId,
            String note
    ) {

        return new TicketingExplanationHistoryEntity(explanation, action, actorId, note);
    }
}

package dev.bum.audit_service.ticketing.explanation.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SourceType;

import java.time.Instant;

@Entity
@Table(name = "ticketing_explanation_submission")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TicketingExplanationSubmissionEntity {

    // 제출 식별자.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 제출을 받은 소명 건.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "case_id", nullable = false)
    private TicketingExplanationEntity explanation;

    // 사용자가 답변한 소명 회차.
    @Column(name = "round_number", nullable = false)
    private int roundNumber;

    // 사용자가 작성한 제출 본문.
    @Column(nullable = false, columnDefinition = "text")
    private String body;

    // 데이터베이스에서 기록한 제출 시각.
    @Column(nullable = false, updatable = false)
    @ColumnDefault("CURRENT_TIMESTAMP")
    @CreationTimestamp(source = SourceType.DB)
    private Instant submittedAt;

    // 현재 요청 회차의 소명 제출을 생성한다.
    private TicketingExplanationSubmissionEntity(TicketingExplanationEntity explanation, String body) {

        this.explanation = explanation;
        roundNumber = explanation.getCurrentRound();
        this.body = body;
    }

    // 현재 소명 차수의 제출 내역을 생성한다.
    public static TicketingExplanationSubmissionEntity submit(TicketingExplanationEntity explanation, String body) {

        return new TicketingExplanationSubmissionEntity(explanation, body);
    }
}

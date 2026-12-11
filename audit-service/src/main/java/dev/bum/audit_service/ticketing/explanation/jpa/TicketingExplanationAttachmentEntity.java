package dev.bum.audit_service.ticketing.explanation.jpa;

import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.AttachmentFile;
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
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "ticketing_explanation_attachment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TicketingExplanationAttachmentEntity {

    static final String EXTERNAL_PREFIX = "support:";

    // 첨부파일 식별자.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 첨부파일을 포함한 소명 제출.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private TicketingExplanationSubmissionEntity submission;

    // DB 테이블에서 사용하는 첨부파일 고유 키.
    @Column(nullable = false, length = 500)
    private String storageKey;

    // 다운로드에 표시할 파일명.
    @Column(nullable = false)
    private String originalName;

    // 검증된 이미지의 미디어 타입.
    @Column(nullable = false, length = 50)
    private String contentType;

    // 첨부파일 원본 크기.
    @Column(nullable = false)
    private long sizeBytes;

    // 파일 저장소를 연결하기 전에 PostgreSQL에 저장한 이미지 원본.
    @Column(columnDefinition = "bytea")
    private byte[] content;

    // 검증된 첨부파일을 제출과 연결한다.
    private TicketingExplanationAttachmentEntity(
            TicketingExplanationSubmissionEntity submission,
            AttachmentFile file
    ) {

        this.submission = submission;
        storageKey = UUID.randomUUID().toString();
        originalName = file.name();
        contentType = file.contentType();
        content = file.content();
        sizeBytes = content.length;
    }

    // 제출 내역에 첨부 파일을 연결한다.
    public static TicketingExplanationAttachmentEntity attach(
            TicketingExplanationSubmissionEntity submission,
            AttachmentFile file
    ) {

        return new TicketingExplanationAttachmentEntity(submission, file);
    }

    public String storageKey() {
        return storageKey;
    }

    public void markStoredExternally() {
        storageKey = EXTERNAL_PREFIX + storageKey;
        content = null;
    }
}

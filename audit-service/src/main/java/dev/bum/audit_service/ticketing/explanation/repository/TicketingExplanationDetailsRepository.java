package dev.bum.audit_service.ticketing.explanation.repository;

import dev.bum.audit_service.ticketing.explanation.client.ExplanationStorageClient;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationAttachmentEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationAttachmentJpaRepository;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationAttachmentJpaRepository.AttachmentMetadata;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationHistoryEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationHistoryJpaRepository;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationSubmissionEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationSubmissionJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.*;

@Repository
@RequiredArgsConstructor
public class TicketingExplanationDetailsRepository {

    private final TicketingExplanationHistoryJpaRepository historyRepository;
    private final TicketingExplanationSubmissionJpaRepository submissionRepository;
    private final TicketingExplanationAttachmentJpaRepository attachmentRepository;
    private final ExplanationStorageClient storage;

    public void record(TicketingExplanationEntity explanation, Action action, String actor, String note) {

        historyRepository.save(TicketingExplanationHistoryEntity.record(explanation, action, actor, note));
    }

    @Transactional
    public void submit(TicketingExplanationEntity explanation, String body, List<AttachmentFile> attachments) {

        TicketingExplanationSubmissionEntity submission = submissionRepository.save(
                TicketingExplanationSubmissionEntity.submit(explanation, body)
        );

        for (AttachmentFile file : attachments) {
            TicketingExplanationAttachmentEntity attachment = TicketingExplanationAttachmentEntity.attach(submission, file);
            if (storage.enabled()) {
                storage.store(attachment.storageKey(), file.content());
                attachment.markStoredExternally();
            }
            attachmentRepository.save(attachment);
        }
    }

    public Optional<AttachmentFile> attachment(long caseId, long attachmentId) {

        return attachmentRepository.findContentByCaseIdAndAttachmentId(caseId, attachmentId)
                .map(file -> new AttachmentFile(file.getOriginalName(), file.getContentType(),
                        file.getContent() != null ? file.getContent()
                                : storage.read(file.getStorageKey().substring("support:".length()))));
    }

    public List<History> history(long caseId) {

        return historyRepository.findHistoryByCaseId(caseId).stream()
                .map(row -> History.builder()
                        .action(row.getAction())
                        .round(row.getRoundNumber())
                        .actorId(row.getActorId())
                        .note(row.getNote())
                        .detectionLogId(row.getDetectionLogId())
                        .detectedAt(row.getDetectedAt() == null ? null : row.getDetectedAt().atOffset(ZoneOffset.UTC))
                        .createdAt(row.getCreatedAt().atOffset(ZoneOffset.UTC))
                        .build())
                .toList();
    }

    public List<Submission> submissions(long caseId) {

        Map<Long, List<Attachment>> attachmentsBySubmission = new HashMap<>();

        for (AttachmentMetadata metadata : attachmentRepository.findMetadataByCaseId(caseId)) {
            Attachment file = new Attachment(metadata.getId(), metadata.getOriginalName(),
                    metadata.getContentType(), metadata.getSizeBytes());

            attachmentsBySubmission.computeIfAbsent(metadata.getSubmissionId(), ignored -> new ArrayList<>()).add(file);
        }

        return submissionRepository.findAllByExplanationIdOrderByRoundNumberAsc(caseId).stream()
                .map(submission -> Submission.builder()
                        .id(submission.getId())
                        .round(submission.getRoundNumber())
                        .body(submission.getBody())
                        .submittedAt(submission.getSubmittedAt().atOffset(ZoneOffset.UTC))
                        .attachments(attachmentsBySubmission.getOrDefault(submission.getId(), List.of()))
                        .build())
                .toList();
    }
}

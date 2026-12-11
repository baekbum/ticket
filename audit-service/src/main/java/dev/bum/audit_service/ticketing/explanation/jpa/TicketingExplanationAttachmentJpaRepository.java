package dev.bum.audit_service.ticketing.explanation.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TicketingExplanationAttachmentJpaRepository extends JpaRepository<TicketingExplanationAttachmentEntity, Long> {

    @Query("""
            select a.originalName as originalName, a.contentType as contentType,
                   a.content as content, a.storageKey as storageKey
            from TicketingExplanationAttachmentEntity a
            where a.submission.explanation.id = :caseId and a.id = :attachmentId
              and (a.content is not null or a.storageKey like 'support:%')
            """)
    Optional<AttachmentContent> findContentByCaseIdAndAttachmentId(
            @Param("caseId") long caseId,
            @Param("attachmentId") long attachmentId
    );

    @Query("""
            select a.submission.id as submissionId, a.id as id, a.originalName as originalName,
                   a.contentType as contentType, a.sizeBytes as sizeBytes
            from TicketingExplanationAttachmentEntity a
            where a.submission.explanation.id = :caseId
              and (a.content is not null or a.storageKey like 'support:%')
            order by a.id
            """)
    List<AttachmentMetadata> findMetadataByCaseId(@Param("caseId") long caseId);

    interface AttachmentContent {
        String getOriginalName();

        String getContentType();

        byte[] getContent();

        String getStorageKey();
    }

    interface AttachmentMetadata {
        long getSubmissionId();

        long getId();

        String getOriginalName();

        String getContentType();

        long getSizeBytes();
    }
}

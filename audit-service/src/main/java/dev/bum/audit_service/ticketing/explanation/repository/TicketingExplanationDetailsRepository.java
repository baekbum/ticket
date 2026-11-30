package dev.bum.audit_service.ticketing.explanation.repository;

import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.*;

@Repository
public class TicketingExplanationDetailsRepository {

    private final JdbcClient jdbc;

    TicketingExplanationDetailsRepository(JdbcTemplate jdbcTemplate) {

        this.jdbc = JdbcClient.create(jdbcTemplate);
    }

    public void record(TicketingExplanationEntity explanation, Action action, String actor, String note) {

        Long logId = (action == Action.REQUEST || action == Action.REQUEST_AGAIN) ? explanation.getDetectionLog().getId() : null;

        jdbc.sql("""
                insert into ticketing_explanation_history (case_id, round_number, action, actor_id, note, detection_log_id)
                values (:caseId, :round, :action, :actor, :note, :logId)
                """)
                .param("caseId", explanation.getId())
                .param("round", explanation.getCurrentRound())
                .param("action", action.name())
                .param("actor", actor)
                .param("note", note)
                .param("logId", logId)
                .update();
    }

    public void submit(long caseId, int round, String body, List<AttachmentFile> attachments) {

        long submissionId = jdbc.sql("""
                insert into ticketing_explanation_submission (case_id, round_number, body)
                values (:caseId, :round, :body) returning id
                """)
                .param("caseId", caseId)
                .param("round", round)
                .param("body", body)
                .query(Long.class)
                .single();

        for (AttachmentFile file : attachments) {
            jdbc.sql("""
                    insert into ticketing_explanation_attachment
                      (submission_id, storage_key, original_name, content_type, size_bytes, content)
                    values (:submissionId, :key, :name, :type, :size, :content)
                    """)
                    .param("submissionId", submissionId)
                    .param("key", UUID.randomUUID().toString())
                    .param("name", file.name())
                    .param("type", file.contentType())
                    .param("size", file.content().length)
                    .param("content", file.content())
                    .update();
        }
    }

    public Optional<AttachmentFile> attachment(long caseId, long attachmentId) {

        return jdbc.sql("""
                select a.original_name, a.content_type, a.content
                from ticketing_explanation_attachment a
                join ticketing_explanation_submission s on s.id = a.submission_id
                where s.case_id = :caseId and a.id = :attachmentId and a.content is not null
                """)
                .param("caseId", caseId)
                .param("attachmentId", attachmentId)
                .query((rs, rowNum) -> new AttachmentFile(rs.getString(1), rs.getString(2), rs.getBytes(3)))
                .optional();
    }

    public List<History> history(long caseId) {

        return jdbc.sql("""
                select h.action, h.round_number as round, h.actor_id, h.note, h.detection_log_id,
                       l.occurred_at as detected_at, h.created_at
                from ticketing_explanation_history h
                left join ticketing_detection_log l on l.id = h.detection_log_id
                where h.case_id = :caseId order by h.id
                """)
                .param("caseId", caseId)
                .query(History.class)
                .list();
    }

    public List<Submission> submissions(long caseId) {

        Map<Long, List<Attachment>> attachments = new HashMap<>();

        jdbc.sql("""
                select a.submission_id, a.id, a.original_name, a.content_type, a.size_bytes
                from ticketing_explanation_attachment a
                join ticketing_explanation_submission s on s.id = a.submission_id
                where s.case_id = :caseId and a.content is not null order by a.id
                """)
                .param("caseId", caseId)
                .query(rs -> {
                    Attachment file = new Attachment(
                            rs.getLong("id"), rs.getString("original_name"),
                            rs.getString("content_type"), rs.getLong("size_bytes")
                    );

                    attachments.computeIfAbsent(rs.getLong("submission_id"), ignored -> new ArrayList<>()).add(file);
                });

        return jdbc.sql("""
                select id, round_number, body, submitted_at
                from ticketing_explanation_submission where case_id = :caseId order by round_number
                """)
                .param("caseId", caseId)
                .query((rs, rowNum) -> {
                    long id = rs.getLong("id");

                    return new Submission(
                            id,
                            rs.getInt("round_number"),
                            rs.getString("body"),
                            rs.getObject("submitted_at", OffsetDateTime.class),
                            attachments.getOrDefault(id, List.of())
                    );
                })
                .list();
    }
}

package dev.bum.audit_service.ticketing.explanation.dto;

import dev.bum.common.kafka.ticketing.TicketingDetectionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.time.OffsetDateTime;
import java.time.Instant;
import java.util.List;

public final class TicketingExplanation {

    private TicketingExplanation() {
    }

    public enum Status {
        PENDING_REVIEW, DISMISSED, EXPLANATION_REQUESTED, EXPLANATION_SUBMITTED,
        REEXPLANATION_REQUESTED, EXPLANATION_ACCEPTED, VIOLATION_CONFIRMED
    }

    public enum Decision {
        ACCEPT, REQUEST_AGAIN, REJECT
    }

    public enum Action {
        REQUEST, SUBMIT, REQUEST_AGAIN, ACCEPT, REJECT, DISMISS
    }

    public record Note(@Size(max = 2000) String note) {
    }

    public record Review(
            @NotNull Decision decision,
            @NotNull @PositiveOrZero Integer round,
            @Size(max = 2000) String note
    ) {
    }

    public record SubmissionRequest(
            @NotNull @PositiveOrZero Integer round,
            @NotBlank @Size(max = 5000) String body
    ) {
    }

    @Builder
    public record Case(
            long id,
            long detectionLogId,
            long eventId,
            String userId,
            TicketingDetectionType detectionType,
            Instant detectedAt,
            Status status,
            Instant explanationRequestedAt,
            int currentRound,
            String reviewedBy,
            Instant reviewedAt,
            String reviewNote
    ) {
    }

    @Builder
    public record MyCase(
            long id,
            long eventId,
            TicketingDetectionType detectionType,
            Instant detectedAt,
            Status status,
            Instant explanationRequestedAt,
            int currentRound
    ) {
    }

    @Builder
    public record History(
            Action action,
            int round,
            String actorId,
            String note,
            Long detectionLogId,
            OffsetDateTime detectedAt,
            OffsetDateTime createdAt
    ) {

        public PublicHistory toPublicHistory() {

            return PublicHistory.builder()
                    .action(action)
                    .round(round)
                    .note(note)
                    .detectedAt(detectedAt)
                    .createdAt(createdAt)
                    .build();
        }
    }

    @Builder
    public record PublicHistory(
            Action action,
            int round,
            String note,
            OffsetDateTime detectedAt,
            OffsetDateTime createdAt
    ) {
    }

    public record Attachment(long id, String originalName, String contentType, long sizeBytes) {
    }

    public record AttachmentFile(String name, String contentType, byte[] content) {
    }

    @Builder
    public record ReservationCandidate(
            long reservationId,
            String orderId,
            String eventTitle,
            String reservedDate,
            int ticketCount,
            String status,
            boolean selectable
    ) {
    }

    public record SelectCancellationTarget(@NotNull @Positive Long reservationId, @Positive Long expectedReservationId) {
    }

    public record CancellationTarget(long reservationId, String selectedBy, Instant selectedAt) {
    }

    @Builder
    public record Submission(
            long id,
            int round,
            String body,
            OffsetDateTime submittedAt,
            List<Attachment> attachments
    ) {
    }

    @Builder
    public record Detail(
            Case explanation,
            List<History> history,
            List<Submission> submissions,
            CancellationTarget cancellationTarget,
            TicketingExplanationSanction.Result sanction
    ) {
    }

    public record MyDetail(MyCase explanation, List<PublicHistory> history, List<Submission> submissions, Long cancelledReservationId) {
    }
}

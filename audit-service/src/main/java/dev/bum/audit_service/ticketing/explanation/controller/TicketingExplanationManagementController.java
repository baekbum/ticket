package dev.bum.audit_service.ticketing.explanation.controller;

import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.CancellationTarget;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Case;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Detail;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Note;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.ReservationCandidate;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Review;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.SelectCancellationTarget;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.Status;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanationSanction.CancelReservation;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanationSanction.Preview;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanationSanction.Result;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanationSanction.SuspendAccount;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationAttachments;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationCancellationTargetService;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationSanctionService;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationService;
import dev.bum.common.feign.dto.CustomPageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/manage/ticketing-explanations")
public class TicketingExplanationManagementController {

    private final TicketingExplanationService service;
    private final TicketingExplanationCancellationTargetService cancellationTargets;
    private final TicketingExplanationSanctionService sanctions;

    @GetMapping
    public CustomPageResponse<Case> list(
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {

        return service.list(eventId, userId, status, page, size);
    }

    @GetMapping("/{id}")
    public Detail detail(@PathVariable long id) {

        return service.detail(id);
    }

    @PostMapping("/from-detection/{logId}")
    public Case open(
            @PathVariable long logId,
            @AuthenticationPrincipal String actor,
            @Valid @RequestBody(required = false) Note request
    ) {

        return service.openFromDetection(logId, actor, request);
    }

    @GetMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<byte[]> attachment(@PathVariable long id, @PathVariable long attachmentId) {

        return TicketingExplanationAttachments.response(service.attachment(id, attachmentId));
    }

    @PostMapping("/{id}/review")
    public Case review(
            @PathVariable long id,
            @AuthenticationPrincipal String actor,
            @Valid @RequestBody Review review
    ) {

        return service.review(id, actor, review);
    }

    @GetMapping("/{id}/reservation-candidates")
    public CustomPageResponse<ReservationCandidate> reservationCandidates(
            @PathVariable long id,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(20) int size
    ) {

        return cancellationTargets.candidates(id, page, size, authorization);
    }

    @PutMapping("/{id}/cancellation-target")
    public CancellationTarget selectCancellationTarget(
            @PathVariable long id,
            @AuthenticationPrincipal String actor,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody SelectCancellationTarget selection
    ) {

        return cancellationTargets.select(id, actor, selection, authorization);
    }

    @GetMapping("/{id}/sanction-preview")
    public Preview sanctionPreview(@PathVariable long id, @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {

        return sanctions.preview(id, authorization);
    }

    @PutMapping("/{id}/reservation-cancellation")
    public Result cancelReservation(
            @PathVariable long id,
            @AuthenticationPrincipal String actor,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody CancelReservation request
    ) {

        return sanctions.cancelReservation(id, actor, request, authorization);
    }

    @PutMapping("/{id}/account-suspension")
    public Result suspendAccount(
            @PathVariable long id,
            @AuthenticationPrincipal String actor,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestBody SuspendAccount request
    ) {

        return sanctions.suspendAccount(id, actor, request, authorization);
    }
}

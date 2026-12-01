package dev.bum.audit_service.ticketing.explanation.controller;

import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.MyCase;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.MyDetail;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.SubmissionRequest;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationAttachments;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationService;
import dev.bum.common.feign.dto.CustomPageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/ticketing-explanations/me")
public class TicketingExplanationController {

    private final TicketingExplanationService service;

    @GetMapping
    public CustomPageResponse<MyCase> listMine(
            @AuthenticationPrincipal String userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {

        return service.listMine(userId, page, size);
    }

    @GetMapping("/{id}")
    public MyDetail detailMine(@PathVariable long id, @AuthenticationPrincipal String userId) {

        return service.detailMine(id, userId);
    }

    @PostMapping(path = "/{id}/submissions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public MyCase submit(
            @PathVariable long id,
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody SubmissionRequest request
    ) {

        return service.submit(id, userId, request, List.of());
    }

    @PostMapping(path = "/{id}/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MyCase submitWithFiles(
            @PathVariable long id,
            @AuthenticationPrincipal String userId,
            @Valid @RequestPart("submission") SubmissionRequest request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files
    ) {

        return service.submit(id, userId, request, files);
    }

    @GetMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<byte[]> attachment(
            @PathVariable long id,
            @PathVariable long attachmentId,
            @AuthenticationPrincipal String userId
    ) {

        return TicketingExplanationAttachments.response(service.attachmentMine(id, attachmentId, userId));
    }
}

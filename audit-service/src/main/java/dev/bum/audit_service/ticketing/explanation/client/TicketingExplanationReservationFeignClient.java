package dev.bum.audit_service.ticketing.explanation.client;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.service.ticket.reservation.dto.CancelReservationRequest;
import dev.bum.common.service.ticket.reservation.dto.ReservationCondRequest;
import dev.bum.common.service.ticket.reservation.dto.ReservationDetailResponse;
import dev.bum.common.service.ticket.reservation.dto.ReservationResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "ticketing-explanation-reservation-client",
        url = "${app.ticketing-explanation.ticket-url:http://localhost:8082}", path = "/api/v1/manage/reservation")
public interface TicketingExplanationReservationFeignClient {

    @PostMapping("/select")
    CustomPageResponse<ReservationResponse> search(
            @RequestBody ReservationCondRequest condition,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    );

    @GetMapping("/select/id/{id}")
    ReservationResponse find(@PathVariable("id") long id, @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization);

    @GetMapping("/select/detail/{id}")
    ReservationDetailResponse findDetail(@PathVariable("id") long id, @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization);

    @PutMapping("/cancel/id/{id}")
    ResponseEntity<Void> cancel(
            @PathVariable("id") long id,
            @RequestBody CancelReservationRequest request,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    );

    @PostMapping("/{id}/refunds")
    ResponseEntity<Void> refund(
            @PathVariable("id") long id,
            @RequestBody CancelReservationRequest request,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    );

    @PutMapping("/{id}/sanction-refunds/{caseId}")
    ResponseEntity<Void> cancelWithDeferredRefund(
            @PathVariable("id") long id,
            @PathVariable("caseId") long caseId,
            @RequestParam("userId") String userId,
            @RequestParam("eventId") long eventId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    );
}

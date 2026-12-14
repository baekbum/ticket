package dev.bum.audit_service.ticketing;

import dev.bum.audit_service.security.SecurityConfig;
import dev.bum.audit_service.ticketing.detection.controller.TicketingDetectionLogController;
import dev.bum.audit_service.ticketing.detection.service.TicketingDetectionLogPersistenceService;
import dev.bum.audit_service.ticketing.explanation.controller.TicketingExplanationController;
import dev.bum.audit_service.ticketing.explanation.controller.TicketingExplanationManagementController;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.SelectCancellationTarget;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.SubmissionRequest;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanationSanction;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationCancellationTargetService;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationSanctionService;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationService;
import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.jwt.JwtTokenProvider;
import dev.bum.common.kafka.ticketing.TicketingDetectionType;
import dev.bum.common.security.TokenState;
import dev.bum.common.security.TokenStateStore;
import dev.bum.common.service.audit.dto.TicketingDetectionLogCondRequest;
import dev.bum.common.service.audit.dto.TicketingDetectionLogDetailResponse;
import dev.bum.common.service.audit.dto.TicketingDetectionLogListResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({TicketingDetectionLogController.class, TicketingExplanationController.class,
        TicketingExplanationManagementController.class})
@ContextConfiguration(classes = {TicketingDetectionLogController.class, TicketingExplanationController.class,
        TicketingExplanationManagementController.class, SecurityConfig.class})
class TicketingDetectionLogControllerTest {

    private static final String URL = "/api/v1/ticketing-detection-log/select";
    private static final String DETAIL_URL = URL + "/id/{id}";

    @Autowired MockMvc mvc;
    @MockitoBean JwtTokenProvider jwtTokenProvider;
    @MockitoBean TokenStateStore tokenStateStore;
    @MockitoBean TicketingDetectionLogPersistenceService persistenceService;
    @MockitoBean TicketingExplanationService explanations;
    @MockitoBean TicketingExplanationCancellationTargetService cancellationTargets;
    @MockitoBean TicketingExplanationSanctionService sanctions;

    @Test
    void admin_can_filter_and_receive_the_list_page() throws Exception {
        authenticate("admin", "ROLE_ADMIN");
        Instant from = Instant.parse("2026-11-24T00:00:00Z");
        TicketingDetectionType type = TicketingDetectionType.PREPARE_TOO_FAST;
        TicketingDetectionLogCondRequest criteria = TicketingDetectionLogCondRequest.builder()
                .eventId(101L)
                .userId("buyer")
                .sessionKeyHash("a".repeat(64))
                .detectionType(type)
                .occurredFrom(from)
                .occurredTo(null)
                .page(0)
                .size(20)
                .build();
        given(persistenceService.selectByCond(criteria)).willReturn(CustomPageResponse.of(
                List.of(TicketingDetectionLogListResponse.builder()
                        .id(7L)
                        .eventId(101L)
                        .userId("buyer")
                        .detectionType(type)
                        .occurredAt(from)
                        .build()), 20, 0, 1, 1));

        mvc.perform(post(URL).header("Authorization", "Bearer admin").contentType(MediaType.APPLICATION_JSON).content("""
                        {"eventId":101,"userId":"buyer","detectionType":"PREPARE_TOO_FAST",
                         "sessionKeyHash":"%s","occurredFrom":"2026-11-24T09:00:00+09:00","page":0,"size":20}
                        """.formatted("a".repeat(64))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.content[0].eventId").value(101))
                .andExpect(jsonPath("$.content[0].userId").value("buyer"))
                .andExpect(jsonPath("$.content[0].detectionType").value(type.name()))
                .andExpect(jsonPath("$.content[0].occurredAt").value(from.toString()))
                .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test
    void admin_can_read_evidence_and_unknown_ids_return_not_found() throws Exception {
        authenticate("admin", "ROLE_ADMIN");
        String traceId = "ab".repeat(16);
        String sessionHash = "a".repeat(64);
        given(persistenceService.selectById(7L)).willReturn(TicketingDetectionLogDetailResponse.builder()
                .id(7L)
                .eventId(101L)
                .userId("buyer")
                .detectionType(TicketingDetectionType.PREPARE_TOO_FAST)
                .occurredAt(Instant.parse("2026-11-24T00:00:00Z"))
                .traceId(traceId)
                .sessionKeyHash(sessionHash)
                .evidence(Map.of("elapsedMs", 3600, "limitMs", 5000))
                .build());
        given(persistenceService.selectById(8L)).willThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mvc.perform(get(DETAIL_URL, 7L).header("Authorization", "Bearer admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.detectionType").value("PREPARE_TOO_FAST"))
                .andExpect(jsonPath("$.traceId").value(traceId))
                .andExpect(jsonPath("$.sessionKeyHash").value(sessionHash))
                .andExpect(jsonPath("$.evidence.elapsedMs").value(3600))
                .andExpect(jsonPath("$.evidence.limitMs").value(5000));
        mvc.perform(get(DETAIL_URL, 8L).header("Authorization", "Bearer admin")).andExpect(status().isNotFound());
    }

    @Test
    void anonymous_and_regular_users_cannot_query_detection_logs() throws Exception {
        authenticate("buyer", "ROLE_USER");

        mvc.perform(post(URL)).andExpect(status().isForbidden());
        mvc.perform(post(URL).header("Authorization", "Bearer buyer")).andExpect(status().isForbidden());
        mvc.perform(get(DETAIL_URL, 7L)).andExpect(status().isForbidden());
        mvc.perform(get(DETAIL_URL, 7L).header("Authorization", "Bearer buyer")).andExpect(status().isForbidden());

        verifyNoInteractions(persistenceService);
    }

    @Test
    void explanationManagementRejectsRegularUsersAndValidatesNotesForAdmins() throws Exception {

        authenticate("buyer", "ROLE_USER");
        authenticate("admin", "ROLE_ADMIN");
        String url = "/api/v1/manage/ticketing-explanations/from-detection/7";

        mvc.perform(post(url).header("Authorization", "Bearer buyer"))
                .andExpect(status().isForbidden());
        mvc.perform(post(url).header("Authorization", "Bearer admin").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"" + "a".repeat(2001) + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(explanations);

        mvc.perform(post(url).header("Authorization", "Bearer admin")).andExpect(status().isOk());
        verify(explanations).openFromDetection(7L, "admin", null);
    }

    @Test
    void explanationSubmissionUsesAuthenticatedOwner() throws Exception {

        authenticate("buyer", "ROLE_USER");
        String url = "/api/v1/ticketing-explanations/me/7/submissions";

        mvc.perform(post(url)).andExpect(status().isForbidden());

        mvc.perform(post(url).header("Authorization", "Bearer buyer").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"round\":1,\"body\":\"My explanation\",\"userId\":\"another-user\"}"))
                .andExpect(status().isOk());
        verify(explanations).submit(7L, "buyer", new SubmissionRequest(1, "My explanation"), List.of());
    }

    @Test
    void onlyAdminsCanQueryAndSelectCancellationTargets() throws Exception {

        authenticate("buyer", "ROLE_USER");
        authenticate("admin", "ROLE_ADMIN");
        String url = "/api/v1/manage/ticketing-explanations/7";

        mvc.perform(get(url + "/reservation-candidates").header("Authorization", "Bearer buyer"))
                .andExpect(status().isForbidden());
        mvc.perform(put(url + "/cancellation-target").header("Authorization", "Bearer buyer")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reservationId\":31}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(url + "/cancellation-target").header("Authorization", "Bearer admin")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reservationId\":0}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cancellationTargets);

        mvc.perform(get(url + "/reservation-candidates?page=1").header("Authorization", "Bearer admin"))
                .andExpect(status().isOk());
        mvc.perform(put(url + "/cancellation-target").header("Authorization", "Bearer admin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":31,\"expectedReservationId\":29,\"actor\":\"buyer\"}"))
                .andExpect(status().isOk());
        verify(cancellationTargets).candidates(7L, 1, 10, "Bearer admin");
        verify(cancellationTargets).select(7L, "admin", new SelectCancellationTarget(31L, 29L), "Bearer admin");
    }

    @Test
    void onlyAdminsCanCancelAndSuspensionIsHandledOutsideExplanations() throws Exception {

        authenticate("buyer", "ROLE_USER");
        authenticate("admin", "ROLE_ADMIN");
        String url = "/api/v1/manage/ticketing-explanations/7";
        String cancellation = """
                {"reservationId":31,"actor":"buyer"}
                """;
        String suspension = """
                {"suspendUntil":null,"actor":"buyer"}
                """;

        mvc.perform(put(url + "/reservation-cancellation").header("Authorization", "Bearer buyer")
                        .contentType(MediaType.APPLICATION_JSON).content(cancellation))
                .andExpect(status().isForbidden());
        verifyNoInteractions(sanctions);

        mvc.perform(put(url + "/reservation-cancellation").header("Authorization", "Bearer admin")
                        .contentType(MediaType.APPLICATION_JSON).content(cancellation))
                .andExpect(status().isOk());
        verify(sanctions).cancelReservation(7L, "admin", new TicketingExplanationSanction.CancelReservation(31L, null), "Bearer admin");

        mvc.perform(put(url + "/account-suspension").header("Authorization", "Bearer admin")
                        .contentType(MediaType.APPLICATION_JSON).content(suspension))
                .andExpect(status().isNotFound());
    }

    private void authenticate(String userId, String role) {
        given(jwtTokenProvider.validateToken(userId)).willReturn(true);
        given(jwtTokenProvider.getTokenType(userId)).willReturn("access");
        given(jwtTokenProvider.getUserId(userId)).willReturn(userId);
        given(jwtTokenProvider.getTokenVersion(userId)).willReturn(1L);
        given(jwtTokenProvider.getRole(userId)).willReturn(role);
        given(tokenStateStore.get(userId)).willReturn(new TokenState(1L, true, role));
        given(jwtTokenProvider.getAuthentication(userId)).willReturn(new UsernamePasswordAuthenticationToken(
                userId, null, List.of(new SimpleGrantedAuthority(role))));
    }
}

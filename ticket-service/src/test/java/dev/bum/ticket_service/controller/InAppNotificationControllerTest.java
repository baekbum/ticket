package dev.bum.ticket_service.controller;

import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.jwt.JwtTokenProvider;
import dev.bum.common.security.JwtAuthenticationFilter;
import dev.bum.common.security.TokenStateStore;
import dev.bum.common.service.ticket.notification.InAppNotificationType;
import dev.bum.ticket_service.controller.notification.InAppNotificationController;
import dev.bum.ticket_service.dto.notification.InAppNotificationResponse;
import dev.bum.ticket_service.dto.notification.UnreadNotificationResponse;
import dev.bum.ticket_service.security.InternalServiceTokenValidator;
import dev.bum.ticket_service.security.SecurityConfig;
import dev.bum.ticket_service.service.notification.MyNotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InAppNotificationController.class)
@Import({JwtAuthenticationFilter.class, SecurityConfig.class})
class InAppNotificationControllerTest {

    private static final String PATH = "/api/v1/notifications";
    private static final String USER_ID = "user-1";

    @Autowired MockMvc mockMvc;
    @MockitoBean TokenStateStore tokenStateStore;
    @MockitoBean JwtTokenProvider jwtTokenProvider;
    @MockitoBean InternalServiceTokenValidator internalServiceTokenValidator;
    @MockitoBean MyNotificationService notifications;

    @Test
    void requiresAuthenticationForEveryEndpoint() throws Exception {
        mockMvc.perform(get(PATH)).andExpect(status().is4xxClientError());
        mockMvc.perform(get(PATH + "/unread")).andExpect(status().is4xxClientError());
        mockMvc.perform(put(PATH + "/7/read")).andExpect(status().is4xxClientError());
        then(notifications).shouldHaveNoInteractions();
    }

    @Test
    void readsAndUpdatesUsingTheAuthenticatedUser() throws Exception {
        Authentication user = UsernamePasswordAuthenticationToken.authenticated(
                USER_ID, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        InAppNotificationResponse notification = InAppNotificationResponse.builder()
                .notificationId(7L)
                .type(InAppNotificationType.EXPLANATION_REQUESTED)
                .explanationId(3L)
                .title("소명 요청")
                .messagePreview("마이티켓에서 소명 요청 내용을 확인해 주세요.")
                .requestedAt(Instant.parse("2026-12-02T00:00:00Z"))
                .build();
        given(notifications.list(USER_ID, 0, 20)).willReturn(CustomPageResponse.of(List.of(notification), 20, 0, 1, 1));
        given(notifications.unreadStatus(USER_ID)).willReturn(UnreadNotificationResponse.builder().hasUnread(true).build());

        mockMvc.perform(get(PATH).param("userId", "other").with(authentication(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].notificationId").value(7L))
                .andExpect(jsonPath("$.content[0].explanationId").value(3L))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        mockMvc.perform(get(PATH + "/unread").with(authentication(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasUnread").value(true));
        mockMvc.perform(put(PATH + "/7/read").param("userId", "other").with(authentication(user)))
                .andExpect(status().isNoContent());

        then(notifications).should().markRead(USER_ID, 7L);
    }
}

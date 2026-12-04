package dev.bum.auth_service.controller;

import dev.bum.auth_service.exception.BlacklistedUserException;
import dev.bum.auth_service.exception.PasswordIncorrectException;
import dev.bum.auth_service.exception.RedisException;
import dev.bum.auth_service.exception.UserLoginLockedException;
import dev.bum.auth_service.exception.WithdrawnUserException;
import dev.bum.auth_service.security.SecurityConfig;
import dev.bum.auth_service.service.AuthService;
import dev.bum.common.error.ErrorCode;
import dev.bum.common.jwt.JwtTokenProvider;
import dev.bum.common.jwt.dto.TokenResponse;
import dev.bum.common.security.TokenState;
import dev.bum.common.security.TokenStateStore;
import dev.bum.common.service.auth.dto.LoginRequest;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.jsonwebtoken.MalformedJwtException;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(SecurityConfig.class)
@WebMvcTest(AuthController.class)
class AuthControllerTest {
    @MockitoBean private TokenStateStore tokenStateStore;



    @Test
    @DisplayName("관리자 로그인 API는 인증 없이 호출하고 관리자 로그인 서비스로 위임한다")
    void admin_login_success() throws Exception {
        LoginRequest info = new LoginRequest("admin", "admin-password");
        given(authService.adminLoginAndCreateToken(any()))
                .willReturn(TokenResponse.builder()
                        .accessToken("admin-access")
                        .refreshToken("admin-refresh")
                        .build());

        mockMvc.perform(post("/api/v1/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(info)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("admin-access"));

        then(authService).should().adminLoginAndCreateToken(info);
        then(authService).should(never()).LoginAndCreateToken(any());
    }

    @Test
    @DisplayName("로그인 잠금 계정은 비밀번호 재설정 안내와 403 응답을 반환한다")
    void login_locked_account() throws Exception {
        given(authService.LoginAndCreateToken(any()))
                .willThrow(new UserLoginLockedException());
        mockMvc.perform(post("/api/v1/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("user01", "password"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_LOGIN_LOCKED"))
                .andExpect(jsonPath("$.message").value(Matchers.containsString("비밀번호 찾기")));
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtTokenProvider tokenProvider;

    private final String apiVersion = "v1";

    @Test
    @DisplayName("로그인 성공 시 토큰 반환")
    void login_success() throws Exception {
        LoginRequest info = new LoginRequest("user01", "user123!");
        TokenResponse tokens = TokenResponse.builder()
                .accessToken("access-token")
                .refreshToken("refresh-token")
                .build();

        given(authService.LoginAndCreateToken(any())).willReturn(tokens);

        mockMvc.perform(post("/api/" + apiVersion + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(info)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token"));

        then(authService).should().LoginAndCreateToken(info);
    }

    @Test
    @DisplayName("토큰 검증 성공 시 사용자 헤더 반환")
    void validate_token_success() throws Exception {
        String token = "access-token";

        given(tokenProvider.validateToken(token)).willReturn(true);
        given(tokenProvider.getUserId(token)).willReturn("user01");
        given(tokenProvider.getRole(token)).willReturn("ROLE_USER");
        given(tokenProvider.getTokenType(token)).willReturn("access");
        given(tokenProvider.getTokenVersion(token)).willReturn(1L);
        given(tokenStateStore.get("user01")).willReturn(TokenState.builder().version(1L).active(true).role("ROLE_USER").build());

        mockMvc.perform(get("/api/" + apiVersion + "/validate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string("X-User-Id", "user01"))
                .andExpect(header().string("X-User-Role", "ROLE_USER"));

        then(tokenProvider).should().validateToken(token);
        then(tokenProvider).should().getUserId(token);
        then(tokenProvider).should().getRole(token);
    }

    @Test
    void validate_rejects_revoked_access_token() throws Exception {
        given(tokenProvider.validateToken("access")).willReturn(true);
        given(tokenProvider.getTokenType("access")).willReturn("access");
        given(tokenProvider.getUserId("access")).willReturn("user01");
        given(tokenProvider.getRole("access")).willReturn("ROLE_USER");
        given(tokenProvider.getTokenVersion("access")).willReturn(1L);
        given(tokenStateStore.get("user01")).willReturn(TokenState.builder().version(2L).active(true).role("ROLE_USER").build());
        mockMvc.perform(get("/api/v1/validate").header(HttpHeaders.AUTHORIZATION, "Bearer access"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validate_rejects_refresh_token_as_access_token() throws Exception {
        given(tokenProvider.validateToken("refresh")).willReturn(true);
        given(tokenProvider.getTokenType("refresh")).willReturn("refresh");
        mockMvc.perform(get("/api/v1/validate").header(HttpHeaders.AUTHORIZATION, "Bearer refresh"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validate_fails_closed_when_state_store_is_unavailable() throws Exception {
        given(tokenProvider.validateToken("access")).willReturn(true);
        given(tokenProvider.getTokenType("access")).willReturn("access");
        given(tokenProvider.getUserId("access")).willReturn("user01");
        given(tokenProvider.getRole("access")).willReturn("ROLE_USER");
        given(tokenStateStore.get("user01")).willThrow(new IllegalStateException("Redis unavailable"));
        mockMvc.perform(get("/api/v1/validate").header(HttpHeaders.AUTHORIZATION, "Bearer access"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    @DisplayName("Authorization 헤더가 없으면 401 응답")
    void validate_token_without_authorization_header() throws Exception {
        mockMvc.perform(get("/api/" + apiVersion + "/validate"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authorization 헤더가 없거나 Bearer 형식이 아닙니다."))
                .andExpect(jsonPath("$.details").doesNotExist());

        then(tokenProvider).should(never()).validateToken(any());
    }

    @Test
    @DisplayName("Bearer 형식이 아니면 401 응답")
    void validate_token_with_invalid_header_format() throws Exception {
        mockMvc.perform(get("/api/" + apiVersion + "/validate")
                        .header(HttpHeaders.AUTHORIZATION, "access-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authorization 헤더가 없거나 Bearer 형식이 아닙니다."))
                .andExpect(jsonPath("$.details").doesNotExist());

        then(tokenProvider).should(never()).validateToken(any());
    }

    @Test
    @DisplayName("잘못된 토큰이면 403 응답")
    void validate_token_with_invalid_token() throws Exception {
        String token = "invalid-token";

        given(tokenProvider.validateToken(token)).willThrow(new MalformedJwtException("invalid token"));

        mockMvc.perform(get("/api/" + apiVersion + "/validate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"))
                .andExpect(jsonPath("$.message").value("유효하지 않거나 변조된 토큰입니다."))
                .andExpect(jsonPath("$.details").doesNotExist());

        then(tokenProvider).should().validateToken(token);
    }

    @Test
    @DisplayName("토큰 재발급 성공 시 새 토큰 반환")
    void reissue_success() throws Exception {
        String refreshToken = "refresh-token";
        TokenResponse tokens = TokenResponse.builder()
                .accessToken("new-access-token")
                .refreshToken("new-refresh-token")
                .build();

        given(authService.reissueToken(refreshToken)).willReturn(tokens);

        mockMvc.perform(post("/api/" + apiVersion + "/reissue")
                        .header("Authorization-Refresh", "Bearer " + refreshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-access-token"))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh-token"));

        then(authService).should().reissueToken(refreshToken);
    }

    @Test
    @DisplayName("Refresh 토큰 헤더 형식이 잘못되면 400 응답")
    void reissue_with_invalid_header_format() throws Exception {
        mockMvc.perform(post("/api/" + apiVersion + "/reissue")
                        .header("Authorization-Refresh", "refresh-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REQUIRED"))
                .andExpect(jsonPath("$.message").value("Authorization-Refresh 헤더가 없거나 Bearer 형식이 아닙니다."))
                .andExpect(jsonPath("$.details").doesNotExist());

        then(authService).should(never()).reissueToken(any());
    }

    @Test
    @DisplayName("Refresh 토큰 헤더가 없으면 공통 에러 응답")
    void reissue_without_header() throws Exception {
        mockMvc.perform(post("/api/" + apiVersion + "/reissue"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUIRED_HEADER_MISSING"))
                .andExpect(jsonPath("$.message").value("필수 헤더가 누락되었습니다."))
                .andExpect(jsonPath("$.details.headerName").value("Authorization-Refresh"));

        then(authService).should(never()).reissueToken(any());
    }

    @Test
    @DisplayName("로그인 실패 시 공통 에러 응답")
    void login_fail_with_common_error_response() throws Exception {
        LoginRequest info = new LoginRequest("user01", "wrong-password");

        given(authService.LoginAndCreateToken(any()))
                .willThrow(new PasswordIncorrectException("아이디 또는 비밀번호가 일치하지 않습니다."));

        mockMvc.perform(post("/api/" + apiVersion + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(info)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LOGIN_FAILED"))
                .andExpect(jsonPath("$.message").value("아이디 또는 비밀번호가 일치하지 않습니다."))
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    @DisplayName("탈퇴한 계정 로그인 시 전용 오류 응답")
    void login_withdrawn_user() throws Exception {
        LoginRequest info = new LoginRequest("user01", "password");
        given(authService.LoginAndCreateToken(any())).willThrow(new WithdrawnUserException());

        mockMvc.perform(post("/api/" + apiVersion + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(info)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_WITHDRAWN"))
                .andExpect(jsonPath("$.message").value("이미 탈퇴한 사용자입니다."));
    }

    @Test
    @DisplayName("차단 계정 로그인 시 종료일을 응답")
    void login_blacklisted_user_with_end_date() throws Exception {
        LoginRequest info = new LoginRequest("user01", "password");
        given(authService.LoginAndCreateToken(any()))
                .willThrow(new BlacklistedUserException(LocalDate.of(2026, 12, 31)));

        mockMvc.perform(post("/api/" + apiVersion + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(info)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_BLACKLISTED"))
                .andExpect(jsonPath("$.details.blacklistedUntil").value("2026-12-31"));
    }

    @Test
    @DisplayName("무기한 차단 계정 로그인 시 종료일이 없는 응답")
    void login_blacklisted_user_without_end_date() throws Exception {
        LoginRequest info = new LoginRequest("user01", "password");
        given(authService.LoginAndCreateToken(any()))
                .willThrow(new BlacklistedUserException(null));

        mockMvc.perform(post("/api/" + apiVersion + "/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(info)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_BLACKLISTED"))
                .andExpect(jsonPath("$.message").value("무기한 차단된 계정입니다."))
                .andExpect(jsonPath("$.details.blacklistedUntil").value(Matchers.nullValue()));
    }

    @Test
    @DisplayName("토큰 재발급 실패 시 공통 에러 응답")
    void reissue_fail_with_common_error_response() throws Exception {
        String refreshToken = "invalid-refresh-token";

        given(authService.reissueToken(refreshToken))
                .willThrow(new RedisException(ErrorCode.REFRESH_TOKEN_INVALID, "유효하지 않은 Refresh Token입니다."));

        mockMvc.perform(post("/api/" + apiVersion + "/reissue")
                        .header("Authorization-Refresh", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"))
                .andExpect(jsonPath("$.message").value("유효하지 않은 Refresh Token입니다."))
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    @DisplayName("로그아웃 성공 시 204 응답")
    void logout_success() throws Exception {
        String refreshToken = "refresh-token";

        mockMvc.perform(post("/api/" + apiVersion + "/logout")
                        .header("Authorization-Refresh", "Bearer " + refreshToken))
                .andExpect(status().isNoContent());

        then(authService).should().logout(refreshToken);
    }

    @Test
    @DisplayName("로그아웃 Refresh 토큰 헤더 형식이 잘못되면 400 응답")
    void logout_with_invalid_header_format() throws Exception {
        mockMvc.perform(post("/api/" + apiVersion + "/logout")
                        .header("Authorization-Refresh", "refresh-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REFRESH_TOKEN_REQUIRED"))
                .andExpect(jsonPath("$.message").value("Authorization-Refresh 헤더가 없거나 Bearer 형식이 아닙니다."))
                .andExpect(jsonPath("$.details").doesNotExist());

        then(authService).should(never()).logout(any());
    }
}

package dev.bum.ticket_service.controller;

import dev.bum.common.service.ticket.payment.dto.PaymentRefundProcessResponse;
import dev.bum.ticket_service.controller.advice.GatewayRefundExceptionHandler;
import dev.bum.ticket_service.controller.reservation.reservation.ReservationRefundController;
import dev.bum.ticket_service.controller.reservation.reservation.ReservationRefundManagementController;
import dev.bum.ticket_service.exception.reservation.GatewayRefundRequestException;
import dev.bum.ticket_service.service.payment.refund.ReservationRefundService;
import feign.FeignException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ReservationRefundControllerTest {

    ReservationRefundService service=mock(ReservationRefundService.class);
    MockMvc mvc;

    @BeforeEach void setup() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("owner",null));
        mvc=MockMvcBuilders.standaloneSetup(new ReservationRefundController(service), new ReservationRefundManagementController(service))
                .setControllerAdvice(new GatewayRefundExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void nowaitConflictsReturn409WithTheStableProcessingCode() throws Exception {
        when(service.retry("owner",1L,2L)).thenThrow(new CannotAcquireLockException("internal SQL detail"));
        mvc.perform(post("/api/v1/reservation/1/refunds/2/retry")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_PROCESSING"))
                .andExpect(jsonPath("$.message").value("해당 예매에 대한 처리가 진행 중입니다. 잠시 후 다시 시도해 주세요."));
        verify(service,times(1)).retry("owner",1L,2L);
    }

    @Test void unconfirmedResultsAre503WithoutReturningInternalDetails() throws Exception {
        when(service.withdraw("owner",1L,2L)).thenThrow(new GatewayRefundRequestException(
                "GATEWAY_REFUND_UNCONFIRMED",503,"같은 신청으로 다시 시도해주세요.",null));
        mvc.perform(post("/api/v1/reservation/1/refunds/2/withdraw")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("GATEWAY_REFUND_UNCONFIRMED"))
                .andExpect(jsonPath("$.application").doesNotHaveJsonPath());
    }

    @Test
    void refundConflictIncludesTheExistingApplication() throws Exception {

        PaymentRefundProcessResponse application = PaymentRefundProcessResponse.builder()
                .paymentRefundProcessId(2L)
                .refundAmount(12_000)
                .build();
        when(service.retry("owner", 1L, 2L)).thenThrow(new GatewayRefundRequestException(
                "REFUND_REQUEST_CONFLICT", 409, "진행 중인 환불 신청과 내용이 다릅니다.", application));

        mvc.perform(post("/api/v1/reservation/1/refunds/2/retry"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_REQUEST_CONFLICT"))
                .andExpect(jsonPath("$.message").value("진행 중인 환불 신청과 내용이 다릅니다."))
                .andExpect(jsonPath("$.application.paymentRefundProcessId").value(2))
                .andExpect(jsonPath("$.application.refundAmount").value(12_000));
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 409})
    void gatewayRejectionsReturn409WithCodeAndMessage(int gatewayStatus) throws Exception {

        FeignException failure = mock(FeignException.class);
        when(failure.status()).thenReturn(gatewayStatus);
        when(service.retry("owner", 1L, 2L)).thenThrow(failure);

        mvc.perform(post("/api/v1/reservation/1/refunds/2/retry"))
                .andExpect(status().isConflict())
                .andExpect(content().json("""
                        {
                          "code": "GATEWAY_REFUND_REJECTED",
                          "message": "환불 요청이 거절되었습니다. 신청 내용을 확인하거나 기존 신청을 철회해주세요."
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void gatewayFailureReturns503WithCodeAndMessage() throws Exception {

        FeignException failure = mock(FeignException.class);
        when(failure.status()).thenReturn(500);
        when(service.retry("owner", 1L, 2L)).thenThrow(failure);

        mvc.perform(post("/api/v1/reservation/1/refunds/2/retry"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().json("""
                        {
                          "code": "GATEWAY_REFUND_UNCONFIRMED",
                          "message": "환불 결과를 확인하지 못했습니다. 같은 신청으로 다시 시도해주세요."
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void administratorRefundDelegatesToTheExistingRefundFlowForTheReservationOwner() throws Exception {

        mvc.perform(post("/api/v1/manage/reservation/7/refunds").contentType(MediaType.APPLICATION_JSON).content("""
                {"userId":"buyer","eventId":101,"selectedTicketIdList":[55]}
                """))
                .andExpect(status().isOk());

        verify(service).request(eq("buyer"), eq(7L), argThat(request -> request.getEventId() == 101L
                && request.getSelectedTicketIdList().equals(java.util.List.of(55L))));
    }
}

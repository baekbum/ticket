package dev.bum.common.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    // Auth-service
    LOGIN_FAILED("아이디 또는 비밀번호가 일치하지 않습니다."),
    USER_LOGIN_LOCKED("로그인 시도 횟수 초과로 계정이 잠겼습니다. 비밀번호를 재설정해 주세요."),
    USER_BLACKLISTED("차단된 사용자입니다."),
    USER_WITHDRAWN("이미 탈퇴한 사용자입니다."),
    TOKEN_EXPIRED("토큰이 만료되었습니다."),
    INVALID_TOKEN("유효하지 않은 토큰입니다."),
    REFRESH_TOKEN_REQUIRED("Refresh Token이 필요합니다."),
    REFRESH_TOKEN_INVALID("유효하지 않은 Refresh Token입니다."),
    REFRESH_TOKEN_MISMATCH("Refresh Token 정보가 일치하지 않습니다."),
    REDIS_ERROR("Redis 처리 중 오류가 발생했습니다."),

    // User-service
    USER_NOT_FOUND("존재하지 않는 사용자입니다."),
    USER_DUPLICATE("이미 존재하는 사용자입니다."),
    USER_ADDRESS_NOT_FOUND("존재하지 않는 배송지입니다."),

    // Admin-service
    FEIGN_CLIENT_ERROR("외부 서비스 통신 중 오류가 발생했습니다."),

    // Queue-service
    QUEUE_TOKEN_INVALID("유효하지 않은 대기열 토큰입니다."),

    // Ticket-service
    // Event
    EVENT_NOT_FOUND("존재하지 않는 이벤트입니다."),
    EVENT_DUPLICATE("이미 존재하는 이벤트입니다."),
    EVENT_NOT_BOOKABLE("현재 예매할 수 없는 공연입니다."),
    EVENT_LAYOUT_LOCKED("판매가 시작된 회차의 구역 및 좌석 정보는 변경할 수 없습니다."),

    // Area
    AREA_NOT_FOUND("존재하지 않는 구역입니다."),
    AREA_DUPLICATE("이미 존재하는 구역입니다."),
    AREA_LAYOUT_ALREADY_EXISTS("이미 등록된 구역 배치도입니다."),

    // Seat
    SEAT_NOT_FOUND("존재하지 않는 좌석입니다."),
    SEAT_DUPLICATE("이미 존재하는 좌석입니다."),
    SEAT_LAYOUT_ALREADY_EXISTS("이미 등록된 좌석 배치입니다."),
    SEAT_CACHE_NOT_FOUND("좌석 캐시 정보가 존재하지 않습니다."),
    SEAT_ALREADY_OCCUPIED("이미 선택되었거나 예매 완료된 좌석입니다."),
    SEAT_OCCUPATION_FAILED("좌석 선점 처리 중 오류가 발생했습니다."),

    // Reservation
    RESERVATION_NOT_FOUND("존재하지 않는 예매입니다."),
    RESERVATION_DUPLICATE("이미 존재하는 예매입니다."),
    RESERVATION_CANCELLATION_IN_PROGRESS("이미 해당 예매의 취소·환불 처리가 진행 중입니다. 잠시 후 다시 확인해 주세요."),

    // Ticket
    TICKET_NOT_FOUND("존재하지 않는 티켓입니다."),
    TICKET_DUPLICATE("이미 존재하는 티켓입니다."),
    TICKET_LIMIT_EXCEEDED("예매 가능 수량을 초과했습니다."),

    // Payment
    GATEWAY_ACCOUNT_ISSUE_UNCONFIRMED("가상계좌 발급 결과를 확인하지 못했습니다. 같은 결제 요청으로 다시 시도하거나 예매 내역을 확인해주세요."),

    // Queue
    QUEUE_ACCESS_DENIED("대기열 접근 권한이 없습니다."),
    ACTIVE_TOKEN_EXPIRED("좌석 선택 시간이 초과되었습니다. 예매를 다시 시작해주세요."),
    QUEUE_UNAVAILABLE("예매 가능 여부를 일시적으로 확인하지 못했습니다. 잠시 후 다시 시도해주세요."),
    CAPTCHA_UNAVAILABLE("예매 캡차를 일시적으로 처리할 수 없습니다. 잠시 후 다시 시도해주세요."),
    CAPTCHA_CHALLENGE_EXPIRED("예매 캡차가 만료되었습니다. 새 이미지를 발급받아 주세요."),
    CAPTCHA_CHALLENGE_CHANGED("예매 캡차가 바뀌었습니다. 현재 표시된 이미지의 문자를 입력해주세요."),
    CAPTCHA_ATTEMPT_LIMIT_REACHED("예매 캡차 입력 횟수를 초과했습니다. 예매를 다시 시작해주세요."),
    CAPTCHA_REFRESH_RATE_LIMITED("새 이미지 요청 횟수를 초과했습니다. 잠시 후 다시 시도해주세요."),
    CAPTCHA_REQUIRED("비정상적인 접근입니다."),

    // 공통으로 사용
    UNAUTHORIZED("인증이 필요합니다."),
    FORBIDDEN("접근 권한이 없습니다."),
    INVALID_REQUEST("잘못된 요청입니다."),
    VALIDATION_FAILED("요청 값이 올바르지 않습니다."),
    REQUIRED_HEADER_MISSING("필수 헤더가 누락되었습니다."),

    // 기타
    GATEWAY_CARD_PREPARATION_UNCONFIRMED("카드 결제 준비 결과를 확인하지 못했습니다."),
    GATEWAY_METHOD_CHANGE_UNCONFIRMED("기존 카드 승인 또는 결제수단 변경 결과를 확인하지 못했습니다."),
    GATEWAY_PAYMENT_METHOD_CHANGED("결제수단이 변경되었습니다. 예매 내역을 확인해주세요."),
    INTERNAL_SERVER_ERROR("서버 오류가 발생했습니다.");
    private final String message;
}

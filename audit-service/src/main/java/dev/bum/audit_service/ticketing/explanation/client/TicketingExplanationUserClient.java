package dev.bum.audit_service.ticketing.explanation.client;

import dev.bum.common.service.user.user.dto.UserResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;

@Component
public class TicketingExplanationUserClient {

    private final RestClient client;

    TicketingExplanationUserClient(
            RestClient.Builder builder,
            @Value("${app.ticketing-explanation.user-url:http://localhost:8081}") String userUrl
    ) {

        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build());
        factory.setReadTimeout(Duration.ofSeconds(4));

        client = builder.baseUrl(userUrl).requestFactory(factory).build();
    }

    public void suspend(String userId, LocalDate until, String authorization) {

        try {
            UserResponse user = client.put()
                    .uri("/api/v1/manage/blacklist/id/{userId}", userId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .body(new BlacklistRequest(until))
                    .retrieve()
                    .body(UserResponse.class);

            if (user == null || !userId.equals(user.getUserId()) || !Boolean.TRUE.equals(user.getIsBlacklisted())) {
                throw unconfirmed();
            }

            LocalDate actualUntil = user.getBlacklistedUntil();

            if (actualUntil != null && (until == null || actualUntil.isBefore(until))) {
                throw unconfirmed();
            }
        } catch (RestClientException failure) {
            throw unconfirmed();
        }
    }

    private ResponseStatusException unconfirmed() {

        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "계정 정지 결과를 확인할 수 없습니다. 계정 상태를 확인한 뒤 다시 시도해주세요.");
    }

    private record BlacklistRequest(LocalDate until) {
    }
}

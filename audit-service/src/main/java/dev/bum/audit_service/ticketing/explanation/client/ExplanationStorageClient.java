package dev.bum.audit_service.ticketing.explanation.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.net.http.HttpClient;
import java.time.Duration;

@Component
@Slf4j
public class ExplanationStorageClient {

    private static final String PATH = "/internal/explanation-attachments/{key}";

    private final RestClient client;

    public ExplanationStorageClient(
            @Value("${app.explanation.storage.url:}") String baseUrl,
            @Value("${app.explanation.storage.token:}") String token
    ) {
        if (baseUrl.isBlank()) {
            client = null;
            return;
        }
        if (token.isBlank()) {
            throw new IllegalArgumentException("Explanation storage token is required");
        }
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(http);
        requests.setReadTimeout(Duration.ofSeconds(10));
        client = RestClient.builder().baseUrl(baseUrl).requestFactory(requests)
                .defaultHeader("X-Explanation-Storage-Token", token).build();
    }

    public boolean enabled() {
        return client != null;
    }

    public void store(String key, byte[] bytes) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    deleteAfterRollback(key);
                }
            }
        });
        try {
            client.put().uri(PATH, key).contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(bytes).retrieve().toBodilessEntity();
        } catch (RestClientException failure) {
            throw unavailable(failure);
        }
    }

    public byte[] read(String key) {
        if (!enabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Explanation storage is disabled");
        }
        try {
            byte[] bytes = client.get().uri(PATH, key).retrieve().body(byte[].class);
            if (bytes != null && bytes.length > 0) {
                return bytes;
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Explanation attachment is empty");
        } catch (RestClientException failure) {
            throw unavailable(failure);
        }
    }

    private void deleteAfterRollback(String key) {
        try {
            client.delete().uri(PATH, key).retrieve().toBodilessEntity();
        } catch (RestClientException failure) {
            log.warn("Failed to remove rolled-back explanation attachment {}", key);
        }
    }

    private ResponseStatusException unavailable(RestClientException failure) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Explanation storage is unavailable", failure);
    }
}

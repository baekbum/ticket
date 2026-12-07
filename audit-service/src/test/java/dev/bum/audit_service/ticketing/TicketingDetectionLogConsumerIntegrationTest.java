package dev.bum.audit_service.ticketing;

import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogEntity;
import dev.bum.audit_service.ticketing.detection.jpa.TicketingDetectionLogJpaRepository;
import dev.bum.audit_service.ticketing.detection.service.TicketingDetectionLogPersistenceService;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationEntity;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationRepository;
import dev.bum.audit_service.ticketing.explanation.jpa.TicketingExplanationSanctionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.bum.audit_service.config.KafkaConsumerConfig;
import dev.bum.audit_service.ticketing.detection.kafka.TicketingDetectionLogConsumer;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationCancellationTargetService;
import dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanationSanction;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationSanctionService;
import dev.bum.audit_service.ticketing.explanation.service.TicketingExplanationService;
import dev.bum.common.feign.dto.CustomPageResponse;
import dev.bum.common.kafka.dlt.KafkaDltSlackNotifier;
import dev.bum.common.kafka.ticketing.TicketingDetectionLogEvent;
import dev.bum.common.kafka.ticketing.TicketingDetectionType;
import dev.bum.common.service.audit.dto.TicketingDetectionLogCondRequest;
import dev.bum.common.service.audit.dto.TicketingDetectionLogDetailResponse;
import dev.bum.common.service.audit.dto.TicketingDetectionLogListResponse;
import dev.bum.common.service.ticket.payment.dto.PaymentResponse;
import dev.bum.common.service.ticket.payment.enums.PaymentMethod;
import dev.bum.common.service.ticket.reservation.dto.ReservationDetailResponse;
import dev.bum.common.service.ticket.reservation.dto.ReservationResponse;
import dev.bum.common.service.ticket.ticket.dto.TicketResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import dev.bum.audit_service.ticketing.explanation.client.TicketingExplanationReservationFeignClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import javax.imageio.ImageIO;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.mock;
import static dev.bum.audit_service.ticketing.explanation.dto.TicketingExplanation.*;

@SpringJUnitConfig(TicketingDetectionLogConsumerIntegrationTest.Config.class)
@TestPropertySource(properties = {
        "spring.datasource.username=postgres",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.kafka.admin.auto-create=false",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.kafka.producer.value-serializer=org.springframework.kafka.support.serializer.JsonSerializer",
        "spring.kafka.producer.properties.spring.json.add.type.headers=false",
        "topic.ticketing.detection.log.name=ticketing-detection-log",
        "app.kafka.ticketing-detection-log.group-id=ticketing-detection-log-test"
})
@EmbeddedKafka(partitions = 2, topics = {"ticketing-detection-log", "ticketing-detection-log.DLT"})
@DirtiesContext
@EnabledIfEnvironmentVariable(named = "TICKETING_DETECTION_TEST_POSTGRES_PORT", matches = "\\d+")
class TicketingDetectionLogConsumerIntegrationTest {

    private static final ObjectMapper RESERVATION_JSON = new ObjectMapper();
    private static final Map<Long, ReservationResponse> RESERVATIONS = new ConcurrentHashMap<>();
    private static final AtomicReference<String> RESERVATION_SEARCH = new AtomicReference<>();
    private static final List<String> SANCTION_CALLS = new CopyOnWriteArrayList<>();
    private static final Map<Long, JsonNode> SANCTION_CANCEL_REQUESTS = new ConcurrentHashMap<>();
    private static final AtomicBoolean CANCELLATION_RESPONSE_LOST = new AtomicBoolean();
    private static HttpServer ticketService;

    @Configuration
    @EnableTransactionManagement
    @EnableFeignClients(clients = TicketingExplanationReservationFeignClient.class)
    @EntityScan(basePackageClasses = {TicketingDetectionLogEntity.class, TicketingExplanationEntity.class})
    @EnableJpaRepositories(basePackageClasses = {TicketingDetectionLogJpaRepository.class, TicketingExplanationRepository.class})
    @ComponentScan(basePackages = "dev.bum.audit_service.ticketing.explanation",
            excludeFilters = @ComponentScan.Filter(org.springframework.stereotype.Controller.class))
    @ImportAutoConfiguration({DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class,
            JacksonAutoConfiguration.class, KafkaAutoConfiguration.class, RestClientAutoConfiguration.class,
            HttpMessageConvertersAutoConfiguration.class, FeignAutoConfiguration.class})
    @Import({KafkaConsumerConfig.class, TicketingDetectionLogConsumer.class, TicketingDetectionLogPersistenceService.class})
    static class Config {
        @Bean
        dev.bum.common.notification.outbox.NotificationOutboxService notificationOutbox() {
            return mock(dev.bum.common.notification.outbox.NotificationOutboxService.class);
        }

        @Bean
        KafkaDltSlackNotifier kafkaDltSlackNotifier() {
            return mock(KafkaDltSlackNotifier.class);
        }
    }

    @DynamicPropertySource
    static void dependencies(DynamicPropertyRegistry registry) throws IOException {

        int port = Integer.parseInt(System.getenv("TICKETING_DETECTION_TEST_POSTGRES_PORT"));
        registry.add("spring.datasource.url", () -> "jdbc:postgresql://127.0.0.1:" + port + "/ticketing_detection_test");

        ticketService = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ticketService.createContext("/api/v1/manage/reservation/select", exchange -> {
            try (exchange) {
                if (!"Bearer admin-token".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }

                String path = exchange.getRequestURI().getPath();
                Object result;
                if (path.endsWith("/select")) {
                    JsonNode conditions = RESERVATION_JSON.readTree(exchange.getRequestBody());
                    RESERVATION_SEARCH.set(conditions.toString());
                    List<ReservationResponse> found = RESERVATIONS.values().stream()
                            .filter(item -> item.getEventId() == conditions.path("eventId").asLong()
                                    && item.getUserId().equals(conditions.path("userId").asText()))
                            .toList();
                    result = CustomPageResponse.of(found, 10, 0, found.size(), 1);
                } else {
                    ReservationResponse reservation = RESERVATIONS.get(Long.parseLong(path.substring(path.lastIndexOf('/') + 1)));
                    result = path.contains("/select/detail/") && reservation != null
                            ? ReservationDetailResponse.builder()
                                    .reservation(reservation)
                                    .payment(PaymentResponse.builder().method(PaymentMethod.BANK_TRANSFER).build())
                                    .tickets(List.of(TicketResponse.builder().ticketId(55L).status(reservation.getStatus()).build()))
                                    .build()
                            : reservation;
                }

                if (result == null) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }

                sendJson(exchange, result);
            }
        });
        ticketService.createContext("/api/v1/manage/reservation/", exchange -> {
            try (exchange) {
                if (!"Bearer admin-token".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }

                String[] path = exchange.getRequestURI().getPath().split("/");
                boolean deferred = "sanction-refunds".equals(path[path.length - 2]);
                boolean refund = "refunds".equals(path[path.length - 1]);
                long id = Long.parseLong(path[path.length - (deferred ? 3 : refund ? 2 : 1)]);
                SANCTION_CALLS.add((deferred ? "deferred:" : refund ? "refund:" : "cancel:") + id);
                if (!deferred) {
                    SANCTION_CANCEL_REQUESTS.put(id, RESERVATION_JSON.readTree(exchange.getRequestBody()));
                }
                RESERVATIONS.get(id).setStatus("CANCELLED");

                if (deferred && CANCELLATION_RESPONSE_LOST.getAndSet(false)) {
                    exchange.sendResponseHeaders(503, -1);
                    return;
                }

                sendJson(exchange, Map.of("reservationId", id));
            }
        });
        ticketService.start();
        registry.add("app.ticketing-explanation.ticket-url", () -> "http://127.0.0.1:" + ticketService.getAddress().getPort());
    }

    private static void sendJson(HttpExchange exchange, Object result) throws IOException {

        byte[] body = RESERVATION_JSON.writeValueAsBytes(result);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
    }

    @AfterAll
    static void stopTicketService() {
        if (ticketService != null) ticketService.stop(0);
    }

    @Autowired KafkaTemplate<Object, Object> kafkaTemplate;
    @PersistenceContext EntityManager entityManager;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired TicketingDetectionLogJpaRepository detectionLogs;
    @Autowired TicketingDetectionLogPersistenceService persistenceService;
    @Autowired TicketingExplanationService explanations;
    @Autowired TicketingExplanationSanctionService sanctions;
    @Autowired TicketingExplanationSanctionRepository sanctionRepository;
    @Autowired TicketingExplanationCancellationTargetService cancellationTargets;

    @Test
    void repeatedDeliveryKeepsTheOriginalLogAndOtherDetectionTypesAreRecorded() throws Exception {
        String userId = UUID.randomUUID().toString();
        TicketingDetectionType captchaLimit = TicketingDetectionType.CAPTCHA_ATTEMPT_LIMIT_REACHED;
        Map<TicketingDetectionType, Map<String, Object>> additionalEvidence = Map.of(
                TicketingDetectionType.AREA_LAYOUT_ACTIVE_TOKEN_MISSING, Map.of(),
                TicketingDetectionType.AREA_LAYOUT_REFRESH_LIMIT_REACHED, Map.of("refreshCount", 30, "windowMs", 60_000),
                TicketingDetectionType.SEAT_OCCUPATION_CAPTCHA_NOT_PASSED, Map.of(),
                TicketingDetectionType.PREPARE_TOO_FAST, Map.of("elapsedMs", 3600, "limitMs", 5000));
        Instant occurredAt = Instant.parse("2026-11-24T12:34:56Z");
        String firstTraceId = "ab".repeat(16);
        publish(0, detection(userId, captchaLimit, occurredAt, firstTraceId, Map.of("attempts", 5)));
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(countFor(userId)).isEqualTo(1));

        publish(1, detection(userId, captchaLimit, occurredAt.plusSeconds(1), "cd".repeat(16), Map.of("attempts", 6)));
        for (Map.Entry<TicketingDetectionType, Map<String, Object>> entry : additionalEvidence.entrySet()) {
            publish(1, detection(userId, entry.getKey(), occurredAt.plusSeconds(2), null, entry.getValue()));
        }

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(countFor(userId)).isEqualTo(1 + additionalEvidence.size()));
        List<TicketingDetectionType> storedTypes = entityManager.createQuery("""
                select log.detectionType from TicketingDetectionLogEntity log where log.userId = :userId
                """, TicketingDetectionType.class).setParameter("userId", userId).getResultList();
        assertThat(storedTypes).contains(captchaLimit).containsAll(additionalEvidence.keySet());

        TicketingDetectionLogDetailResponse captchaDetail = selectDetail(userId, captchaLimit);
        assertThat(captchaDetail.traceId()).isEqualTo(firstTraceId);
        assertThat(captchaDetail.occurredAt()).isEqualTo(occurredAt);
        assertThat(captchaDetail.sessionKeyHash()).isEqualTo("a".repeat(64));
        assertThat(captchaDetail.evidence()).containsExactlyEntriesOf(Map.of("attempts", 5));
        additionalEvidence.forEach((type, evidence) -> {
            TicketingDetectionLogDetailResponse detail = selectDetail(userId, type);
            assertThat(detail.detectionType()).isEqualTo(type);
            assertThat(detail.evidence()).containsExactlyInAnyOrderEntriesOf(evidence);
        });
        assertThatThrownBy(() -> persistenceService.selectById(Long.MAX_VALUE))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    private TicketingDetectionLogDetailResponse selectDetail(String userId, TicketingDetectionType type) {

        Long id = entityManager.createQuery("""
                select log.id from TicketingDetectionLogEntity log
                where log.userId = :userId and log.detectionType = :type
                """, Long.class)
                .setParameter("userId", userId)
                .setParameter("type", type)
                .getSingleResult();

        return persistenceService.selectById(id);
    }

    @Test
    void list_filters_inclusive_dates_and_pages_in_a_stable_newest_first_order() {
        String buyer = UUID.randomUUID().toString();
        TicketingDetectionType type = TicketingDetectionType.PREPARE_TOO_FAST;
        Instant from = Instant.parse("2026-11-24T12:34:56Z");
        Instant to = from.plusSeconds(60);
        long oldest = insertLog(301L, buyer, type, from);
        long firstAtUpperBound = insertLog(301L, buyer, type, to);
        long secondAtUpperBound = insertLog(301L, buyer, type, to);
        insertLog(301L, buyer, type, from.minusSeconds(1));
        insertLog(301L, buyer, type, to.plusSeconds(1));
        insertLog(302L, buyer, type, to);
        insertLog(301L, buyer + "-other", type, to);
        insertLog(301L, buyer, TicketingDetectionType.CAPTCHA_ATTEMPT_LIMIT_REACHED, to);

        CustomPageResponse<TicketingDetectionLogListResponse> first = persistenceService.selectByCond(
                TicketingDetectionLogCondRequest.builder()
                        .eventId(301L)
                        .userId(" " + buyer + " ")
                        .sessionKeyHash(null)
                        .detectionType(type)
                        .occurredFrom(from)
                        .occurredTo(to)
                        .page(0)
                        .size(2)
                        .build());
        CustomPageResponse<TicketingDetectionLogListResponse> second = persistenceService.selectByCond(
                TicketingDetectionLogCondRequest.builder()
                        .eventId(301L)
                        .userId(buyer)
                        .sessionKeyHash(null)
                        .detectionType(type)
                        .occurredFrom(from)
                        .occurredTo(to)
                        .page(1)
                        .size(2)
                        .build());

        assertThat(first.getContent()).extracting(TicketingDetectionLogListResponse::id)
                .containsExactly(secondAtUpperBound, firstAtUpperBound);
        assertThat(first.getPage().getTotalElements()).isEqualTo(3);
        assertThat(first.getPage().getTotalPages()).isEqualTo(2);
        assertThat(second.getContent()).extracting(TicketingDetectionLogListResponse::id).containsExactly(oldest);
        assertThat(second.getPage().getNumber()).isEqualTo(1);
        String sessionKeyHash = persistenceService.selectById(secondAtUpperBound).sessionKeyHash();
        CustomPageResponse<TicketingDetectionLogListResponse> session = persistenceService.selectByCond(
                TicketingDetectionLogCondRequest.builder()
                        .eventId(301L)
                        .userId(buyer)
                        .sessionKeyHash(sessionKeyHash)
                        .detectionType(type)
                        .occurredFrom(from)
                        .occurredTo(to)
                        .page(0)
                        .size(20)
                        .build());
        assertThat(session.getContent()).extracting(TicketingDetectionLogListResponse::id).containsExactly(secondAtUpperBound);
        assertThatThrownBy(() -> persistenceService.selectByCond(
                TicketingDetectionLogCondRequest.builder()
                        .eventId(301L)
                        .userId(buyer)
                        .sessionKeyHash(null)
                        .detectionType(type)
                        .occurredFrom(to)
                        .occurredTo(from)
                        .page(0)
                        .size(2)
                        .build()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void administratorsOpenOneExplanationPerLogAndReviewEachSubmission() throws Exception {
        String owner = UUID.randomUUID().toString();
        TicketingDetectionType type = TicketingDetectionType.CAPTCHA_ATTEMPT_LIMIT_REACHED;
        Instant first = Instant.parse("2026-11-24T12:34:56Z");
        TicketingDetectionLogEvent initial = detection(owner, type, first, null, Map.of("attempts", 5));
        persistenceService.save(initial);
        persistenceService.save(initial);
        assertThat(explanations.list(101L, owner, null, 0, 20).getContent()).isEmpty();
        assertThat(explanations.listMine(owner, 0, 20).getContent()).isEmpty();

        long selectedLog = selectDetail(owner, type).id();
        Case opened = explanations.openFromDetection(selectedLog, "admin", new Note("Please explain"));
        long caseId = opened.id();
        assertThat(explanations.openFromDetection(selectedLog, "admin", new Note("Duplicate")).id()).isEqualTo(caseId);
        assertThat(explanations.listMine(owner, 0, 20).getContent()).extracting(MyCase::id).containsExactly(caseId);
        assertThat(opened.currentRound()).isEqualTo(1);
        assertThatThrownBy(() -> explanations.submit(caseId, "another-user", new SubmissionRequest(1, "Other"), List.of()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        ByteArrayOutputStream image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", image);
        byte[] screenshot = image.toByteArray();
        MockMultipartFile invalid = new MockMultipartFile("files", "invalid.png", "image/png", new byte[]{1, 2, 3});
        assertThatThrownBy(() -> explanations.submit(caseId, owner, new SubmissionRequest(1, "Invalid evidence"), List.of(invalid)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        MockMultipartFile file = new MockMultipartFile("files", "screenshot.png", "image/png", screenshot);
        MockMultipartFile secondFile = new MockMultipartFile("files", "second.png", "image/png", screenshot);
        explanations.submit(caseId, owner, new SubmissionRequest(1, "First explanation"), List.of(file, secondFile));

        Submission submission = explanations.detail(caseId).submissions().getFirst();
        long unavailableAttachmentId = insertLegacyAttachmentWithoutContent(submission.id());
        List<Attachment> attachments = explanations.detail(caseId).submissions().getFirst().attachments();
        assertThat(attachments).extracting(Attachment::originalName).containsExactly("screenshot.png", "second.png");
        assertThat(attachments).extracting(Attachment::sizeBytes).containsExactly((long) screenshot.length, (long) screenshot.length);
        assertThatThrownBy(() -> explanations.attachment(caseId, unavailableAttachmentId))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        Attachment attachment = attachments.getFirst();
        assertThat(explanations.attachmentMine(caseId, attachment.id(), owner).content()).isEqualTo(screenshot);
        assertThatThrownBy(() -> explanations.attachmentMine(caseId, attachment.id(), "another-user"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        List<History> firstRoundHistory = explanations.detail(caseId).history();
        assertThat(firstRoundHistory.getFirst().detectionLogId()).isEqualTo(selectedLog);
        assertThat(firstRoundHistory.getFirst().detectedAt()).isEqualTo(first.atOffset(ZoneOffset.UTC));
        assertThat(firstRoundHistory.getLast().detectionLogId()).isNull();
        assertThat(firstRoundHistory.getLast().detectedAt()).isNull();
        long otherLog = insertLog(101L, owner, type, first.plusSeconds(20));
        Case other = explanations.openFromDetection(otherLog, "admin", null);
        assertThat(other.id()).isNotEqualTo(caseId);
        assertThat(other.detectionLogId()).isEqualTo(otherLog);
        assertThatThrownBy(() -> explanations.attachment(other.id(), attachment.id()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        explanations.review(caseId, "admin", new Review(Decision.REQUEST_AGAIN, 1, "More details"));
        explanations.submit(caseId, owner, new SubmissionRequest(2, "Second explanation"), List.of());
        assertThatThrownBy(() -> explanations.review(caseId, "admin", new Review(Decision.REJECT, 1, "Stale")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> explanations.review(caseId, "a".repeat(51), new Review(Decision.ACCEPT, 2, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(explanations.detail(caseId).explanation().status()).isEqualTo(Status.EXPLANATION_SUBMITTED);

        assertThat(explanations.review(caseId, "admin", new Review(Decision.ACCEPT, 2, null)).status())
                .isEqualTo(Status.EXPLANATION_ACCEPTED);
        assertThat(explanations.detailMine(caseId, owner).submissions())
                .extracting(Submission::body).containsExactly("First explanation", "Second explanation");
        assertThat(explanations.detail(caseId).history()).extracting(History::action)
                .containsExactly(Action.REQUEST, Action.SUBMIT, Action.REQUEST_AGAIN, Action.SUBMIT, Action.ACCEPT);
        assertThat(explanations.openFromDetection(selectedLog, "admin", new Note("Duplicate")).id()).isEqualTo(caseId);
    }

    @Test
    void filtersTestLogsAndSerializesConcurrentSubmissions() throws Exception {
        String owner = UUID.randomUUID().toString();
        TicketingDetectionType type = TicketingDetectionType.PREPARE_TOO_FAST;
        Instant occurredAt = Instant.parse("2026-11-24T13:00:00Z");
        persistenceService.save(detection(owner, type, occurredAt, null, Map.of("test", true)));
        assertThat(explanations.list(null, owner, null, 0, 20).getContent()).isEmpty();
        long testLog = insertLog(0L, owner, type, occurredAt);
        assertThatThrownBy(() -> explanations.openFromDetection(testLog, "admin", new Note("Test")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));

        long id = explanations.openFromDetection(insertLog(101L, owner, type, occurredAt), "admin", new Note("Explain")).id();
        CyclicBarrier start = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> submit = () -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    explanations.submit(id, owner, new SubmissionRequest(1, "My explanation"), List.of());
                    return 200;
                } catch (ResponseStatusException e) {
                    return e.getStatusCode().value();
                }
            };
            Future<Integer> first = executor.submit(submit);
            Future<Integer> second = executor.submit(submit);
            assertThat(java.util.List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
        assertThat(explanations.detail(id).submissions()).hasSize(1);
        assertThat(explanations.review(id, "admin", new Review(Decision.REJECT, 1, "Reason")).status())
                .isEqualTo(Status.VIOLATION_CONFIRMED);
    }

    @Test
    void cancellationTargetsUseTheDetectedUserAndEventAndRejectStaleSelections() throws Exception {

        String owner = UUID.randomUUID().toString();
        String token = "Bearer admin-token";
        long log = insertLog(101L, owner, TicketingDetectionType.PREPARE_TOO_FAST, Instant.parse("2026-11-24T13:00:00Z"));
        long id = explanations.openFromDetection(log, "admin", null).id();

        assertThatThrownBy(() -> cancellationTargets.candidates(id, 0, 10, token))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));

        explanations.submit(id, owner, new SubmissionRequest(1, "Explanation"), List.of());
        explanations.review(id, "admin", new Review(Decision.REJECT, 1, "Reason"));

        reservation(301L, 101L, owner, "PAID");
        reservation(302L, 101L, owner, "CANCELLED");
        reservation(306L, 101L, owner, "EXPIRED");
        reservation(303L, 101L, "another-user", "PAID");
        reservation(304L, 102L, owner, "PAID");
        reservation(305L, 101L, owner, "PENDING_PAYMENT");

        assertThat(cancellationTargets.candidates(id, 0, 10, token).getContent())
                .extracting(ReservationCandidate::reservationId, ReservationCandidate::selectable)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple(301L, true),
                        org.assertj.core.groups.Tuple.tuple(302L, false), org.assertj.core.groups.Tuple.tuple(305L, true),
                        org.assertj.core.groups.Tuple.tuple(306L, false));
        JsonNode search = RESERVATION_JSON.readTree(RESERVATION_SEARCH.get());
        assertThat(search.path("userId").asText()).isEqualTo(owner);
        assertThat(search.path("eventId").asLong()).isEqualTo(101L);

        for (long other : List.of(303L, 304L)) {
            assertThatThrownBy(() -> cancellationTargets.select(id, "admin", new SelectCancellationTarget(other, null), token))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        for (long unavailable : List.of(302L, 306L)) {
            assertThatThrownBy(() -> cancellationTargets.select(id, "admin", new SelectCancellationTarget(unavailable, null), token))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        }
        assertThat(explanations.detail(id).cancellationTarget()).isNull();

        CancellationTarget selected = cancellationTargets.select(id, "admin", new SelectCancellationTarget(301L, null), token);
        assertThat(selected.reservationId()).isEqualTo(301L);
        assertThat(cancellationTargets.select(id, "admin", new SelectCancellationTarget(301L, null), token).selectedBy())
                .isEqualTo("admin");

        assertThatThrownBy(() -> cancellationTargets.select(id, "second", new SelectCancellationTarget(305L, null), token))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        cancellationTargets.select(id, "second", new SelectCancellationTarget(305L, 301L), token);
        assertThat(explanations.detail(id).cancellationTarget()).satisfies(target -> {
            assertThat(target.reservationId()).isEqualTo(305L);
            assertThat(target.selectedBy()).isEqualTo("second");
            assertThat(target.selectedAt()).isNotNull();
        });
    }

    @Test
    void paidBankReservationCancelsBeforeCollectingAnAccountAndRecoversALostResponse() throws Exception {

        String owner = UUID.randomUUID().toString();
        String token = "Bearer admin-token";
        long id = rejectedExplanation(owner);
        reservation(403L, 101L, owner, "PAID");
        cancellationTargets.select(id, "admin", new SelectCancellationTarget(403L, null), token);

        assertThat(sanctions.preview(id, token).refundAccountRequired()).isTrue();

        TicketingExplanationSanction.CancelReservation cancellation = new TicketingExplanationSanction.CancelReservation(403L, null);
        CANCELLATION_RESPONSE_LOST.set(true);
        TicketingExplanationSanction.Result unconfirmed = sanctions.cancelReservation(id, "admin", cancellation, token);
        assertThat(unconfirmed.cancellationCompletedAt()).isNull();
        TicketingExplanationSanction.Result completed = sanctions.cancelReservation(id, "admin", cancellation, token);

        assertThat(completed.cancellationCompletedAt()).isNotNull();
        assertThat(completed.suspensionCompletedAt()).isNull();
        assertThat(SANCTION_CALLS).filteredOn(call -> call.endsWith("403"))
                .containsExactly("deferred:403");
        assertThat(explanations.detailMine(id, owner).cancelledReservationId()).isEqualTo(403L);
    }

    @Test
    void cancelOutstandingReservationRecordsCompletion() throws Exception {

        String owner = UUID.randomUUID().toString();
        String token = "Bearer admin-token";
        long id = rejectedExplanation(owner);
        reservation(404L, 101L, owner, "PENDING_PAYMENT");
        cancellationTargets.select(id, "admin", new SelectCancellationTarget(404L, null), token);

        TicketingExplanationSanction.Result completed = sanctions.cancelReservation(id, "admin",
                new TicketingExplanationSanction.CancelReservation(404L, null), token);

        assertThat(completed.cancellationCompletedAt()).isNotNull();
        assertThat(completed.suspensionCompletedAt()).isNull();
        assertThat(SANCTION_CALLS).contains("cancel:404");
    }

    @Test
    void retainsLegacySanctionHistoryWhenReadingCancellation() throws Exception {

        String owner = UUID.randomUUID().toString();
        String token = "Bearer admin-token";
        long id = rejectedExplanation(owner);
        reservation(405L, 101L, owner, "PENDING_PAYMENT");
        cancellationTargets.select(id, "admin", new SelectCancellationTarget(405L, null), token);
        new TransactionTemplate(transactionManager).executeWithoutResult(ignored -> entityManager.createNativeQuery("""
                insert into ticketing_explanation_sanction
                (case_id, reservation_id, action, requested_by, requested_at, cancellation_completed_at, last_failure)
                values (:caseId, 405, 'CANCEL_AND_SUSPEND', 'admin', now(), now(), '이전 계정 정지 실패')
                """).setParameter("caseId", id).executeUpdate());

        TicketingExplanationSanction.Result previous = sanctions.cancelReservation(id, "admin",
                new TicketingExplanationSanction.CancelReservation(405L, null), token);
        assertThat(previous.cancellationCompletedAt()).isNotNull();
        assertThat(previous.suspensionFailure()).isEqualTo("이전 계정 정지 실패");
        assertThat(previous.suspensionRequestedAt()).isNull();
        assertThat(SANCTION_CALLS).doesNotContain("cancel:405");
    }

    @Test
    void concurrentSanctionRequestReturnsConflictWhileTheRowIsLocked() throws Exception {

        String owner = UUID.randomUUID().toString();
        String token = "Bearer admin-token";
        long id = rejectedExplanation(owner);
        long reservationId = 406L;
        reservation(reservationId, 101L, owner, "PENDING_PAYMENT");
        cancellationTargets.select(id, "admin", new SelectCancellationTarget(reservationId, null), token);
        TicketingExplanationSanction.CancelReservation cancellation =
                new TicketingExplanationSanction.CancelReservation(reservationId, null);
        sanctions.cancelReservation(id, "admin", cancellation, token);

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            new TransactionTemplate(transactionManager).executeWithoutResult(ignored -> {
                sanctionRepository.findLockedByCaseId(id).orElseThrow();

                Future<?> contender = executor.submit(() ->
                        assertThatThrownBy(() -> sanctions.cancelReservation(id, "other-admin", cancellation, token))
                                .isInstanceOfSatisfying(ResponseStatusException.class, failure -> {
                                    assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                                    assertThat(failure.getReason()).contains("다른 관리자가 제재를 실행 중");
                                }));
                assertThat(contender).succeedsWithin(Duration.ofSeconds(5));
            });
        }
    }

    private long rejectedExplanation(String owner) throws Exception {

        long log = insertLog(101L, owner, TicketingDetectionType.PREPARE_TOO_FAST, Instant.parse("2026-11-24T13:00:00Z"));
        long id = explanations.openFromDetection(log, "admin", null).id();
        explanations.submit(id, owner, new SubmissionRequest(1, "Explanation"), List.of());
        explanations.review(id, "admin", new Review(Decision.REJECT, 1, "Reason"));
        return id;
    }

    private void reservation(long id, long eventId, String userId, String status) {

        RESERVATIONS.put(id, ReservationResponse.builder()
                .reservationId(id)
                .eventId(eventId)
                .userId(userId)
                .status(status)
                .build());
    }

    private long insertLog(Long eventId, String userId, TicketingDetectionType type, Instant occurredAt) {

        TicketingDetectionLogEntity log = TicketingDetectionLogEntity.builder()
                .eventId(eventId)
                .userId(userId)
                .sessionKeyHash(UUID.randomUUID().toString().replace("-", "").repeat(2))
                .detectionType(type)
                .occurredAt(occurredAt)
                .build();

        return detectionLogs.save(log).getId();
    }

    private long insertLegacyAttachmentWithoutContent(long submissionId) {

        String storageKey = UUID.randomUUID().toString();
        new TransactionTemplate(transactionManager).executeWithoutResult(ignored -> entityManager.createNativeQuery("""
                insert into ticketing_explanation_attachment (submission_id, storage_key, original_name, content_type, size_bytes)
                values (:submissionId, :storageKey, 'old-screenshot.png', 'image/png', 20)
                """)
                .setParameter("submissionId", submissionId)
                .setParameter("storageKey", storageKey)
                .executeUpdate());

        return entityManager.createQuery("""
                select a.id from TicketingExplanationAttachmentEntity a where a.storageKey = :storageKey
                """, Long.class).setParameter("storageKey", storageKey).getSingleResult();
    }

    private void publish(int partition, TicketingDetectionLogEvent event) throws Exception {
        kafkaTemplate.send("ticketing-detection-log", partition, event.getUserId(), event).get(10, TimeUnit.SECONDS);
    }

    private long countFor(String userId) {

        return entityManager.createQuery("""
                select count(log) from TicketingDetectionLogEntity log where log.userId = :userId
                """, Long.class).setParameter("userId", userId).getSingleResult();
    }

    private TicketingDetectionLogEvent detection(
            String userId, TicketingDetectionType detectionType, Instant occurredAt, String traceId,
            Map<String, Object> evidence
    ) {
        return TicketingDetectionLogEvent.builder()
                .eventId(101L)
                .userId(userId)
                .sessionKeyHash("a".repeat(64))
                .detectionType(detectionType)
                .traceId(traceId)
                .occurredAt(occurredAt)
                .evidence(evidence)
                .build();
    }
}

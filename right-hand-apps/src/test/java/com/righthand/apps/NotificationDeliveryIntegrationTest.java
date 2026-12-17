package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.notification.service.notification.CreateNotificationCommand;
import com.righthand.notification.service.delivery.NotificationDeliveryService;
import com.righthand.notification.service.notification.NotificationService;
import com.righthand.notification.service.notification.NotificationView;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
        "right-hand.notification.webhook-allowed-hosts=127.0.0.1,.webhooks.test",
        "right-hand.notification.retry-backoff-seconds=0"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationDeliveryIntegrationTest {
    private static final int MAX_ATTEMPTS = 5;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationDeliveryService deliveryService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<HttpServer> servers = new ArrayList<>();

    @BeforeEach
    void clearWebhookTables() {
        jdbcTemplate.update("delete from rh_notification_delivery");
        jdbcTemplate.update("delete from rh_notification_webhook");
    }

    @AfterEach
    void stopServers() {
        for (HttpServer server : servers) {
            server.stop(0);
        }
        servers.clear();
    }

    @Test
    void webhookCreationValidatesUrlShapeAndAllowlist() throws Exception {
        TestActor actor = createActor("webhook-url-validation");

        postWebhook(actor, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("url"));
        postWebhook(actor, webhookBody("   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("url"));
        String urlPrefix = "http://127.0.0.1/";
        String oversizedUrl = urlPrefix + "a".repeat(2049 - urlPrefix.length());
        assertThat(oversizedUrl).hasSize(2049);
        postWebhook(actor, webhookBody(oversizedUrl))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("url"));

        for (String invalidUrl : List.of(
                "ftp://127.0.0.1/hook",
                "http://user:secret@127.0.0.1/hook",
                "http://127.0.0.1/hook#fragment",
                "http:///hook")) {
            postWebhook(actor, webhookBody(invalidUrl))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_WEBHOOK_URL"));
        }
        postWebhook(actor, webhookBody("http://not-allowed.example/hook"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WEBHOOK_HOST_NOT_ALLOWED"));
        postWebhook(actor, webhookBody("http://webhooks.test/hook"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WEBHOOK_HOST_NOT_ALLOWED"));

        MvcResult subdomain = postWebhook(actor, webhookBody("https://sub.webhooks.test/hook"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.url").value("https://sub.webhooks.test/hook"))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn();
        long subdomainId = readLong(subdomain.getResponse().getContentAsString(), "$.id");
        assertThat(subdomainId).isPositive();
        assertThat(subdomain.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/notifications/webhooks/" + subdomainId);
        postWebhook(actor, webhookBody("http://127.0.0.1:8080/hook"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.enabled").value(true));
        assertThat(webhookCount(actor.userId())).isEqualTo(2);
    }

    @Test
    void webhookListingIsOwnerScopedAndPaginated() throws Exception {
        TestActor owner = createActor("webhook-list-owner");
        TestActor other = createActor("webhook-list-other");
        long first = registerWebhook(owner, "http://127.0.0.1:8101/first");
        long second = registerWebhook(owner, "http://127.0.0.1:8102/second");
        long third = registerWebhook(owner, "http://127.0.0.1:8103/third");
        long otherWebhook = registerWebhook(other, "http://127.0.0.1:8104/other");

        mockMvc.perform(get(API_PATH + "/notifications/webhooks?page=0&size=2").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value((int) third))
                .andExpect(jsonPath("$.items[0].url").value("http://127.0.0.1:8103/third"))
                .andExpect(jsonPath("$.items[0].enabled").value(true))
                .andExpect(jsonPath("$.items[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$.items[1].id").value((int) second));
        mockMvc.perform(get(API_PATH + "/notifications/webhooks?page=1&size=2").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) first));
        mockMvc.perform(get(API_PATH + "/notifications/webhooks?page=2&size=2").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get(API_PATH + "/notifications/webhooks?page=-1&size=20").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/notifications/webhooks?page=0&size=0").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/notifications/webhooks?page=0&size=101").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/notifications/webhooks").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) otherWebhook));
        mockMvc.perform(get(API_PATH + "/notifications/webhooks").with(auth("mgt-subject")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void webhookDeletionSoftDisablesAndIsOwnerOnly() throws Exception {
        TestActor owner = createActor("webhook-delete-owner");
        TestActor other = createActor("webhook-delete-other");
        long webhookId = registerWebhook(owner, "http://127.0.0.1:8201/hook");

        mockMvc.perform(delete(API_PATH + "/notifications/webhooks/{id}", webhookId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_WEBHOOK_ACCESS_DENIED"));
        mockMvc.perform(delete(API_PATH + "/notifications/webhooks/{id}", webhookId)
                        .with(auth("mgt-subject")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_WEBHOOK_ACCESS_DENIED"));
        mockMvc.perform(delete(API_PATH + "/notifications/webhooks/999999999999").with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_WEBHOOK_NOT_FOUND"));

        mockMvc.perform(delete(API_PATH + "/notifications/webhooks/{id}", webhookId).with(owner.caller()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mockMvc.perform(get(API_PATH + "/notifications/webhooks").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) webhookId))
                .andExpect(jsonPath("$.items[0].enabled").value(false));
        assertThat(jdbcTemplate.queryForObject(
                        "select enabled from rh_notification_webhook where id = ?", Boolean.class, webhookId))
                .isFalse();
        mockMvc.perform(delete(API_PATH + "/notifications/webhooks/{id}", webhookId).with(owner.caller()))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from rh_notification_webhook where id = ?", Integer.class, webhookId))
                .isEqualTo(1);
    }

    @Test
    void webhookCreationIsIdempotentPerOwnerAndUrl() throws Exception {
        TestActor owner = createActor("webhook-idempotent-owner");
        TestActor other = createActor("webhook-idempotent-other");
        String url = "http://127.0.0.1:8301/hook";

        MvcResult first = postWebhook(owner, webhookBody(url))
                .andExpect(status().isCreated())
                .andReturn();
        long firstId = readLong(first.getResponse().getContentAsString(), "$.id");
        String firstCreatedAt = JsonPath.read(first.getResponse().getContentAsString(), "$.createdAt");
        MvcResult duplicate = postWebhook(owner, webhookBody(url))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) firstId))
                .andExpect(jsonPath("$.url").value(url))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.createdAt").value(firstCreatedAt))
                .andReturn();
        assertThat(duplicate.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/notifications/webhooks/" + firstId);
        MvcResult padded = postWebhook(owner, webhookBody("  " + url + "  "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) firstId))
                .andExpect(jsonPath("$.url").value(url))
                .andReturn();
        assertThat(padded.getResponse().getContentAsString()).contains("\"url\":\"" + url + "\"");
        assertThat(webhookCount(owner.userId())).isEqualTo(1);

        long otherId = registerWebhook(other, url);
        assertThat(otherId).isNotEqualTo(firstId);
        assertThat(webhookCount(other.userId())).isEqualTo(1);

        mockMvc.perform(delete(API_PATH + "/notifications/webhooks/{id}", firstId).with(owner.caller()))
                .andExpect(status().isNoContent());
        postWebhook(owner, webhookBody(url))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) firstId))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.createdAt").value(firstCreatedAt));
        assertThat(webhookCount(owner.userId())).isEqualTo(1);
    }

    @Test
    void notificationCreationEnqueuesOnlyOncePerEnabledWebhook() throws Exception {
        TestActor owner = createActor("delivery-enqueue-owner");
        long firstWebhook = registerWebhook(owner, "http://127.0.0.1:8401/first");
        long secondWebhook = registerWebhook(owner, "http://127.0.0.1:8402/second");
        mockMvc.perform(delete(API_PATH + "/notifications/webhooks/{id}", secondWebhook)
                        .with(owner.caller()))
                .andExpect(status().isNoContent());

        String dedupeKey = "delivery-enqueue-" + UUID.randomUUID();
        NotificationView notification = createNotification(owner, "Enqueue title", dedupeKey);
        NotificationView replay = createNotification(owner, "Replay title", dedupeKey);
        assertThat(replay.id()).isEqualTo(notification.id());
        List<Long> initialWebhooks = deliveryWebhookIds(notification.id());
        assertThat(initialWebhooks).containsExactly(firstWebhook);
        DeliveryRow delivery = deliveryRow(singleDeliveryId(notification.id()));
        assertThat(delivery.status()).isEqualTo("PENDING");
        assertThat(delivery.attempts()).isZero();
        assertThat(delivery.lastError()).isNull();
        assertThat(delivery.nextAttemptAt()).isNotNull();

        long thirdWebhook = registerWebhook(owner, "http://127.0.0.1:8403/third");
        assertThat(createNotification(owner, "Replay after add", dedupeKey).id())
                .isEqualTo(notification.id());
        assertThat(deliveryWebhookIds(notification.id())).containsExactly(firstWebhook);

        long taskId = 9_300_000L
                + Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 100_000L);
        publishInTransaction(new ImageGenerationCompletedEvent(
                taskId,
                owner.userId(),
                null,
                null,
                777L,
                "https://cdn.example.test/result.png"));
        Long eventNotificationId = jdbcTemplate.queryForObject(
                "select id from rh_notification where user_id = ? and dedupe_key = ?",
                Long.class,
                owner.userId(),
                "image-generation:" + taskId + ":succeeded");
        assertThat(eventNotificationId).isNotNull();
        assertThat(deliveryWebhookIds(eventNotificationId)).containsExactly(firstWebhook, thirdWebhook);
        assertThat(jdbcTemplate.queryForObject(
                        "select count(*) from rh_notification_delivery "
                                + "where notification_id = ? and status = 'PENDING'",
                        Integer.class,
                        eventNotificationId))
                .isEqualTo(2);
    }

    @Test
    void processDuePostsNotificationJsonToEnabledWebhook() throws Exception {
        TestActor owner = createActor("delivery-success-owner");
        AtomicInteger hits = new AtomicInteger();
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            method.set(exchange.getRequestMethod());
            path.set(exchange.getRequestURI().getPath());
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/hooks/notify");
        NotificationView notification = createNotification(owner, "Delivery title", "delivery-" + UUID.randomUUID());
        long deliveryId = singleDeliveryId(notification.id());

        assertThat(deliveryService.processDue()).isEqualTo(1);

        assertThat(hits.get()).isEqualTo(1);
        assertThat(method.get()).isEqualTo("POST");
        assertThat(path.get()).isEqualTo("/hooks/notify");
        assertThat(contentType.get()).isEqualTo("application/json");
        String payload = body.get();
        assertThat(((Number) JsonPath.read(payload, "$.notificationId")).longValue())
                .isEqualTo(notification.id());
        assertThat((String) JsonPath.read(payload, "$.type")).isEqualTo("DIRECT_TEST");
        assertThat((String) JsonPath.read(payload, "$.title")).isEqualTo("Delivery title");
        assertThat((String) JsonPath.read(payload, "$.body")).isEqualTo("Delivery title body");
        assertThat((String) JsonPath.read(payload, "$.resourceType")).isEqualTo("TASK");
        assertThat((String) JsonPath.read(payload, "$.resourceId")).isEqualTo("42");
        assertThat((String) JsonPath.read(payload, "$.createdAt"))
                .isEqualTo(notification.createdAt().toString());

        DeliveryRow delivered = deliveryRow(deliveryId);
        assertThat(delivered.status()).isEqualTo("SUCCEEDED");
        assertThat(delivered.attempts()).isEqualTo(1);
        assertThat(delivered.lastError()).isNull();
        assertThat(deliveryService.processDue()).isZero();
        assertThat(hits.get()).isEqualTo(1);
    }

    @Test
    void failedDeliveryRetriesThenSucceedsWithSafeLastError() throws Exception {
        TestActor owner = createActor("delivery-retry-owner");
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (hits.incrementAndGet() == 1) {
                byte[] response = "secret-response-body".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/plain");
                exchange.sendResponseHeaders(500, response.length);
                exchange.getResponseBody().write(response);
            } else {
                exchange.sendResponseHeaders(204, -1);
            }
            exchange.close();
        });
        String url = serverUrl(server) + "/retry";
        registerWebhook(owner, url);
        NotificationView notification = createNotification(owner, "Retry title", "retry-" + UUID.randomUUID());
        long deliveryId = singleDeliveryId(notification.id());

        assertThat(deliveryService.processDue()).isEqualTo(1);
        DeliveryRow failed = deliveryRow(deliveryId);
        assertThat(failed.status()).isEqualTo("PENDING");
        assertThat(failed.attempts()).isEqualTo(1);
        assertThat(failed.lastError()).isEqualTo("HTTP_STATUS_500");
        assertThat(failed.lastError()).doesNotContain("secret-response-body", url, "127.0.0.1");

        assertThat(deliveryService.processDue()).isEqualTo(1);
        DeliveryRow delivered = deliveryRow(deliveryId);
        assertThat(delivered.status()).isEqualTo("SUCCEEDED");
        assertThat(delivered.attempts()).isEqualTo(2);
        assertThat(delivered.lastError()).isNull();
        assertThat(hits.get()).isEqualTo(2);
    }

    @Test
    void exhaustedRetriesMarkDeliveryFailed() throws Exception {
        TestActor owner = createActor("delivery-exhausted-owner");
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/unavailable");
        NotificationView notification = createNotification(owner, "Exhausted title", "exhausted-" + UUID.randomUUID());
        long deliveryId = singleDeliveryId(notification.id());

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            assertThat(deliveryService.processDue()).isEqualTo(1);
            DeliveryRow row = deliveryRow(deliveryId);
            assertThat(row.attempts()).isEqualTo(attempt);
            assertThat(row.lastError()).isEqualTo("HTTP_STATUS_503");
            if (attempt < MAX_ATTEMPTS) {
                assertThat(row.status()).isEqualTo("PENDING");
            } else {
                assertThat(row.status()).isEqualTo("FAILED");
            }
        }
        assertThat(deliveryService.processDue()).isZero();
        assertThat(hits.get()).isEqualTo(MAX_ATTEMPTS);
    }

    @Test
    void disallowedWebhookHostIsNotContactedAtDeliveryTime() throws Exception {
        TestActor owner = createActor("delivery-disallowed-owner");
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startWildcardServer(exchange -> {
            hits.incrementAndGet();
            new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        long webhookId = insertWebhookDirectly(
                owner.userId(), "http://localhost:" + server.getAddress().getPort() + "/hook");
        NotificationView notification = createNotification(owner, "Disallowed title", "disallowed-" + UUID.randomUUID());
        List<Long> deliveryWebhooks = deliveryWebhookIds(notification.id());
        assertThat(deliveryWebhooks).containsExactly(webhookId);
        long deliveryId = singleDeliveryId(notification.id());

        assertThat(deliveryService.processDue()).isEqualTo(1);

        assertThat(hits.get()).isZero();
        DeliveryRow row = deliveryRow(deliveryId);
        assertThat(row.status()).isEqualTo("FAILED");
        assertThat(row.attempts()).isEqualTo(1);
        assertThat(row.lastError()).isEqualTo("WEBHOOK_HOST_NOT_ALLOWED");
    }

    @Test
    void disabledWebhookIsNotEnqueuedAndPendingDeliveryFailsWithoutContact() throws Exception {
        TestActor owner = createActor("delivery-disabled-owner");
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        long webhookId = registerWebhook(owner, serverUrl(server) + "/disabled");
        NotificationView pending = createNotification(owner, "Pending title", "pending-" + UUID.randomUUID());
        long deliveryId = singleDeliveryId(pending.id());

        mockMvc.perform(delete(API_PATH + "/notifications/webhooks/{id}", webhookId).with(owner.caller()))
                .andExpect(status().isNoContent());
        DeliveryRow cancelled = deliveryRow(deliveryId);
        assertThat(cancelled.status()).isEqualTo("FAILED");
        assertThat(cancelled.attempts()).isEqualTo(1);
        assertThat(cancelled.lastError()).isEqualTo("WEBHOOK_DISABLED");
        NotificationView afterDisable = createNotification(
                owner, "After disable", "after-disable-" + UUID.randomUUID());
        assertThat(deliveryWebhookIds(afterDisable.id())).isEmpty();

        assertThat(deliveryService.processDue()).isZero();
        assertThat(hits.get()).isZero();
        assertThat(jdbcTemplate.queryForObject(
                        "select enabled from rh_notification_webhook where id = ?", Boolean.class, webhookId))
                .isFalse();
    }

    @Test
    void processDueFailsPendingDeliveryForWebhookDisabledOutOfBand() throws Exception {
        TestActor owner = createActor("delivery-out-of-band-owner");
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        long webhookId = registerWebhook(owner, serverUrl(server) + "/out-of-band");
        NotificationView notification = createNotification(
                owner, "Out of band title", "out-of-band-" + UUID.randomUUID());
        long deliveryId = singleDeliveryId(notification.id());
        jdbcTemplate.update("update rh_notification_webhook set enabled = false where id = ?", webhookId);

        assertThat(deliveryService.processDue()).isEqualTo(1);
        assertThat(hits.get()).isZero();
        DeliveryRow row = deliveryRow(deliveryId);
        assertThat(row.status()).isEqualTo("FAILED");
        assertThat(row.attempts()).isEqualTo(1);
        assertThat(row.lastError()).isEqualTo("WEBHOOK_DISABLED");
    }

    @Test
    void redirectResponseIsTreatedAsFailureAndNotFollowed() throws Exception {
        TestActor owner = createActor("delivery-redirect-owner");
        AtomicInteger hookHits = new AtomicInteger();
        AtomicInteger redirectedHits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if ("/hook".equals(exchange.getRequestURI().getPath())) {
                hookHits.incrementAndGet();
                exchange.getResponseHeaders().add("Location", "/redirected");
                exchange.sendResponseHeaders(302, -1);
            } else {
                redirectedHits.incrementAndGet();
                exchange.sendResponseHeaders(204, -1);
            }
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/hook");
        NotificationView notification = createNotification(owner, "Redirect title", "redirect-" + UUID.randomUUID());
        long deliveryId = singleDeliveryId(notification.id());

        assertThat(deliveryService.processDue()).isEqualTo(1);
        DeliveryRow redirectFailure = deliveryRow(deliveryId);
        assertThat(redirectFailure.status()).isEqualTo("PENDING");
        assertThat(redirectFailure.attempts()).isEqualTo(1);
        assertThat(redirectFailure.lastError()).isEqualTo("HTTP_STATUS_302");
        assertThat(hookHits.get()).isEqualTo(1);
        assertThat(redirectedHits.get()).isZero();

        for (int attempt = 2; attempt <= MAX_ATTEMPTS; attempt++) {
            assertThat(deliveryService.processDue()).isEqualTo(1);
        }
        DeliveryRow exhausted = deliveryRow(deliveryId);
        assertThat(exhausted.status()).isEqualTo("FAILED");
        assertThat(exhausted.attempts()).isEqualTo(MAX_ATTEMPTS);
        assertThat(exhausted.lastError()).isEqualTo("HTTP_STATUS_302");
        assertThat(hookHits.get()).isEqualTo(MAX_ATTEMPTS);
        assertThat(redirectedHits.get()).isZero();
    }

    @Test
    void webhookEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get(API_PATH + "/notifications/webhooks"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post(API_PATH + "/notifications/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://127.0.0.1/hook\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(delete(API_PATH + "/notifications/webhooks/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private ResultActions postWebhook(TestActor actor, String body) throws Exception {
        return mockMvc.perform(post(API_PATH + "/notifications/webhooks")
                .with(actor.caller())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String webhookBody(String url) {
        return objectMapper.writeValueAsString(new CreateWebhookBody(url));
    }

    private long registerWebhook(TestActor actor, String url) throws Exception {
        MvcResult result = postWebhook(actor, webhookBody(url))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private NotificationView createNotification(TestActor actor, String title, String dedupeKey) {
        return notificationService.create(new CreateNotificationCommand(
                actor.userId(), "DIRECT_TEST", title, title + " body", "TASK", "42", dedupeKey));
    }

    private int webhookCount(long userId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from rh_notification_webhook where user_id = ?", Integer.class, userId);
    }

    private List<Long> deliveryWebhookIds(long notificationId) {
        return jdbcTemplate.queryForList(
                "select webhook_id from rh_notification_delivery where notification_id = ? order by webhook_id",
                Long.class,
                notificationId);
    }

    private List<Long> deliveryIdsFor(long notificationId) {
        return jdbcTemplate.queryForList(
                "select id from rh_notification_delivery where notification_id = ? order by id",
                Long.class,
                notificationId);
    }

    private long singleDeliveryId(long notificationId) {
        List<Long> ids = deliveryIdsFor(notificationId);
        assertThat(ids).hasSize(1);
        return ids.getFirst();
    }

    private DeliveryRow deliveryRow(long deliveryId) {
        return jdbcTemplate.queryForObject(
                "select id, notification_id, webhook_id, status, attempts, next_attempt_at, last_error "
                        + "from rh_notification_delivery where id = ?",
                (resultSet, rowNumber) -> new DeliveryRow(
                        resultSet.getLong("id"),
                        resultSet.getLong("notification_id"),
                        resultSet.getLong("webhook_id"),
                        resultSet.getString("status"),
                        resultSet.getInt("attempts"),
                        resultSet.getObject("next_attempt_at", OffsetDateTime.class).toInstant(),
                        resultSet.getString("last_error")),
                deliveryId);
    }

    private long insertWebhookDirectly(long userId, String url) {
        jdbcTemplate.update(
                "insert into rh_notification_webhook (user_id, url, enabled, created_at) values (?, ?, true, ?)",
                userId,
                url,
                toDbTime(Instant.now()));
        return jdbcTemplate.queryForObject(
                "select id from rh_notification_webhook where user_id = ? and url = ?",
                Long.class,
                userId,
                url);
    }

    private HttpServer startServer(HttpHandler handler) throws IOException {
        return startServer(new InetSocketAddress("127.0.0.1", 0), handler);
    }

    private HttpServer startWildcardServer(HttpHandler handler) throws IOException {
        return startServer(new InetSocketAddress(0), handler);
    }

    private HttpServer startServer(InetSocketAddress address, HttpHandler handler) throws IOException {
        HttpServer server = HttpServer.create(address, 0);
        server.createContext("/", handler);
        server.start();
        servers.add(server);
        return server;
    }

    private static String serverUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void publishInTransaction(Object... events) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (Object event : events) {
                eventPublisher.publishEvent(event);
            }
        });
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(userId, caller);
    }

    private static OffsetDateTime toDbTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record CreateWebhookBody(String url) {
    }

    private record TestActor(long userId, RequestPostProcessor caller) {
    }

    private record DeliveryRow(
            long id,
            long notificationId,
            long webhookId,
            String status,
            int attempts,
            Instant nextAttemptAt,
            String lastError) {
    }
}

package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.notification.repository.NotificationDeliveryRepository;
import com.righthand.notification.repository.NotificationRepository;
import com.righthand.notification.repository.NotificationWebhookRepository;
import com.righthand.notification.service.notification.CreateNotificationCommand;
import com.righthand.notification.service.delivery.NotificationDeliveryService;
import com.righthand.notification.service.notification.NotificationService;
import com.righthand.notification.service.notification.NotificationView;
import com.righthand.notification.service.webhook.NotificationWebhookUrlPolicy;
import com.righthand.realtime.repository.JdbcRealtimeSignalOutbox;
import com.righthand.realtime.service.outbox.RealtimeOutboxRetentionScheduler;
import com.righthand.realtime.service.outbox.RealtimeOutboxRetentionService;
import com.righthand.realtime.service.hub.RealtimeSignal;
import com.righthand.realtime.service.outbox.RealtimeSignalOutbox;
import com.righthand.realtime.service.outbox.RealtimeSignalOutboxRetention;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
        "right-hand.notification.webhook-allowed-hosts=127.0.0.1",
        "right-hand.notification.retry-backoff-seconds=0",
        "right-hand.notification.webhook-signing-secret=" + OpsHardeningIntegrationTest.SIGNING_SECRET,
        "right-hand.notification.instance-id=ops-instance-a"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpsHardeningIntegrationTest {
    static final String SIGNING_SECRET = "ops-hardening-signing-secret";
    private static final int DELIVERY_BATCH_SIZE = 20;
    private static final int DELIVERY_MAX_ATTEMPTS = 5;
    private static final long DELIVERY_LEASE_SECONDS = 60;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationDeliveryService deliveryService;

    @Autowired
    private NotificationDeliveryRepository deliveryRepository;

    @Autowired
    private NotificationWebhookRepository webhookRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationWebhookUrlPolicy urlPolicy;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private Clock clock;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcRealtimeSignalOutbox jdbcOutbox;

    @Autowired
    private RealtimeSignalOutbox outbox;

    @Autowired
    private RealtimeOutboxRetentionService outboxRetentionService;

    @Autowired
    private ApplicationContext applicationContext;

    private final List<HttpServer> servers = new ArrayList<>();

    @BeforeEach
    void resetState() {
        jdbcTemplate.update("delete from rh_notification_delivery");
        jdbcTemplate.update("delete from rh_notification_webhook");
        jdbcTemplate.update("delete from rh_notification where dedupe_key like ?", "ops-hardening-%");
        jdbcTemplate.update(
                "delete from rh_realtime_signal_outbox where channel like ?", "ops-retention-%");
    }

    @AfterEach
    void cleanUp() {
        for (HttpServer server : servers) {
            server.stop(0);
        }
        servers.clear();
        jdbcTemplate.update("delete from rh_notification_delivery");
        jdbcTemplate.update("delete from rh_notification_webhook");
        jdbcTemplate.update("delete from rh_notification where dedupe_key like ?", "ops-hardening-%");
        jdbcTemplate.update(
                "delete from rh_realtime_signal_outbox where channel like ?", "ops-retention-%");
    }

    @Test
    void outboxRetentionDeletesOnlyRowsOlderThanCutoffAndKeepsReplayRows() {
        Instant now = Instant.parse("2024-06-01T00:00:00Z");
        Instant cutoff = now.minus(Duration.ofHours(24));
        String channel = "ops-retention-boundary-" + UUID.randomUUID();
        insertOutbox(channel, 1, cutoff.minusMillis(1));
        insertOutbox(channel, 2, cutoff);
        insertOutbox(channel, 3, cutoff.plusMillis(1));
        RealtimeOutboxRetentionService retention = new RealtimeOutboxRetentionService(
                jdbcOutbox, Clock.fixed(now, ZoneOffset.UTC), 24, 1000);

        assertThat(retention.purgeExpired()).isEqualTo(1);
        assertThat(outbox.readHistory(channel, 0, 10))
                .extracting(RealtimeSignal::seq)
                .containsExactly(2L, 3L);
        assertThat(retention.purgeExpired()).isZero();
        assertThat(outbox.readHistory(channel, 0, 10))
                .extracting(RealtimeSignal::seq)
                .containsExactly(2L, 3L);
    }

    @Test
    void outboxRetentionDeletesInBoundedBatchesAndIsIdempotent() {
        Instant now = Instant.parse("2024-07-01T00:00:00Z");
        Instant cutoff = now.minus(Duration.ofHours(24));
        String channel = "ops-retention-batch-" + UUID.randomUUID();
        String recentChannel = "ops-retention-recent-" + UUID.randomUUID();
        for (int seq = 1; seq <= 5; seq++) {
            insertOutbox(channel, seq, cutoff.minusSeconds(10));
        }
        insertOutbox(recentChannel, 1, cutoff.plusSeconds(10));
        List<Integer> requestedBatchSizes = new ArrayList<>();
        RealtimeSignalOutboxRetention countingOutbox = (cutoffInstant, batchSize) -> {
            requestedBatchSizes.add(batchSize);
            return jdbcOutbox.deleteCreatedBefore(cutoffInstant, batchSize);
        };
        RealtimeOutboxRetentionService retention = new RealtimeOutboxRetentionService(
                countingOutbox, Clock.fixed(now, ZoneOffset.UTC), 24, 2);

        assertThat(retention.purgeExpired()).isEqualTo(5);
        assertThat(requestedBatchSizes).containsExactly(2, 2, 2);
        assertThat(outboxChannelCount(channel)).isZero();
        assertThat(outboxChannelCount(recentChannel)).isEqualTo(1);
        requestedBatchSizes.clear();
        assertThat(retention.purgeExpired()).isZero();
        assertThat(requestedBatchSizes).containsExactly(2);
        assertThat(outboxChannelCount(recentChannel)).isEqualTo(1);
    }

    @Test
    void outboxRetentionRunsWithConfiguredDefaultsWhileSchedulerIsDisabled() {
        assertThat(applicationContext.getBeansOfType(RealtimeOutboxRetentionScheduler.class)).isEmpty();
        String channel = "ops-retention-default-" + UUID.randomUUID();
        Instant now = Instant.now();
        insertOutbox(channel, 1, now.minus(Duration.ofHours(25)));
        insertOutbox(channel, 2, now.minus(Duration.ofMinutes(5)));

        assertThat(outboxRetentionService.purgeExpired()).isGreaterThanOrEqualTo(1L);
        assertThat(outboxChannelCount(channel)).isEqualTo(1);
        assertThat(outbox.readHistory(channel, 0, 10))
                .extracting(RealtimeSignal::seq)
                .containsExactly(2L);
    }

    @Test
    void retentionAndLeaseConfigurationRejectNonPositiveValues() {
        assertThatThrownBy(() -> new RealtimeOutboxRetentionService(jdbcOutbox, clock, 0, 1000))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("outbox-retention-hours");
        assertThatThrownBy(() -> new RealtimeOutboxRetentionService(jdbcOutbox, clock, 24, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("outbox-retention-batch-size");
        assertThatThrownBy(() -> new RealtimeOutboxRetentionScheduler(outboxRetentionService, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("outbox-retention-delay-ms");
        assertThatThrownBy(() -> newDeliveryService("ops-instance-invalid", SIGNING_SECRET, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("delivery-lease-seconds");
    }

    @Test
    void signedWebhookDeliverySendsHmacOverRawJsonBodyAndDeliveryId() throws Exception {
        TestActor owner = createActor("ops-signing-owner");
        AtomicReference<byte[]> capturedBody = new AtomicReference<>();
        AtomicReference<String> capturedSignature = new AtomicReference<>();
        AtomicReference<String> capturedDeliveryId = new AtomicReference<>();
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            capturedBody.set(exchange.getRequestBody().readAllBytes());
            capturedSignature.set(exchange.getRequestHeaders().getFirst("X-Right-Hand-Signature"));
            capturedDeliveryId.set(exchange.getRequestHeaders().getFirst("X-Right-Hand-Delivery-ID"));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/signed");
        NotificationView notification = createNotification(owner, "Signed delivery");
        long deliveryId = singleDeliveryId(notification.id());

        assertThat(deliveryService.processDue()).isEqualTo(1);

        assertThat(hits.get()).isEqualTo(1);
        byte[] payload = capturedBody.get();
        assertThat(payload).isNotEmpty();
        String signature = capturedSignature.get();
        assertThat(signature).matches("sha256=[0-9a-f]{64}");
        assertThat(signature).isEqualTo("sha256=" + hmacSha256Hex(SIGNING_SECRET, payload));
        assertThat(capturedDeliveryId.get()).isEqualTo(Long.toString(deliveryId));
        assertThat(new String(payload, StandardCharsets.UTF_8))
                .contains("\"title\":\"Signed delivery\"");
        DeliveryRow delivered = deliveryRow(deliveryId);
        assertThat(delivered.status()).isEqualTo("SUCCEEDED");
        assertThat(delivered.leaseOwner()).isNull();
        assertThat(delivered.leasedUntil()).isNull();
    }

    @Test
    void unsignedWebhookDeliveryOmitsSignatureButIncludesDeliveryId() throws Exception {
        TestActor owner = createActor("ops-unsigned-owner");
        AtomicReference<String> capturedSignature = new AtomicReference<>("unset");
        AtomicReference<String> capturedDeliveryId = new AtomicReference<>();
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            capturedSignature.set(exchange.getRequestHeaders().getFirst("X-Right-Hand-Signature"));
            capturedDeliveryId.set(exchange.getRequestHeaders().getFirst("X-Right-Hand-Delivery-ID"));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/unsigned");
        NotificationView notification = createNotification(owner, "Unsigned delivery");
        long deliveryId = singleDeliveryId(notification.id());
        NotificationDeliveryService unsignedService =
                newDeliveryService("ops-instance-unsigned", "");

        assertThat(unsignedService.processDue()).isEqualTo(1);

        assertThat(hits.get()).isEqualTo(1);
        assertThat(capturedSignature.get()).isNull();
        assertThat(capturedDeliveryId.get()).isEqualTo(Long.toString(deliveryId));
        assertThat(deliveryRow(deliveryId).status()).isEqualTo("SUCCEEDED");
    }

    @Test
    void deliveryQueryEndpointIsOwnerScopedPaginatedFilterableAndValidated() throws Exception {
        TestActor owner = createActor("ops-delivery-query-owner");
        TestActor other = createActor("ops-delivery-query-other");
        long ownerWebhook = registerWebhook(owner, "http://127.0.0.1:1/hook");
        long otherWebhook = registerWebhook(other, "http://127.0.0.1:1/hook");
        NotificationView first = createNotification(owner, "First delivery");
        NotificationView second = createNotification(owner, "Second delivery");
        NotificationView third = createNotification(owner, "Third delivery");
        NotificationView otherNotification = createNotification(other, "Other delivery");
        long firstDelivery = singleDeliveryId(first.id());
        long secondDelivery = singleDeliveryId(second.id());
        long thirdDelivery = singleDeliveryId(third.id());
        long otherDelivery = singleDeliveryId(otherNotification.id());
        Instant base = Instant.parse("2026-02-01T10:00:00Z");
        Instant tied = base.plusSeconds(10);
        updateDelivery(firstDelivery, "PENDING", 0, null, base, base.plusSeconds(1));
        updateDelivery(secondDelivery, "SUCCEEDED", 1, null, tied, base.plusSeconds(31));
        updateDelivery(thirdDelivery, "FAILED", 3, "HTTP_STATUS_500", tied, base.plusSeconds(32));
        updateDelivery(otherDelivery, "FAILED", 2, "HTTP_STATUS_503", base.plusSeconds(20), base.plusSeconds(21));

        MvcResult firstPage = mockMvc.perform(get(API_PATH + "/notifications/deliveries?page=0&size=2")
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value((int) thirdDelivery))
                .andExpect(jsonPath("$.items[1].id").value((int) secondDelivery))
                .andExpect(jsonPath("$.items[0].notificationId").value((int) third.id()))
                .andExpect(jsonPath("$.items[0].webhookId").value((int) ownerWebhook))
                .andExpect(jsonPath("$.items[0].status").value("FAILED"))
                .andExpect(jsonPath("$.items[0].attempts").value(3))
                .andExpect(jsonPath("$.items[0].lastError").value("HTTP_STATUS_500"))
                .andExpect(jsonPath("$.items[0].leaseOwner").doesNotExist())
                .andReturn();
        String pageBody = firstPage.getResponse().getContentAsString();
        assertThat(pageBody).doesNotContain(SIGNING_SECRET);
        Map<String, Object> firstItem = JsonPath.read(pageBody, "$.items[0]");
        assertThat(firstItem).containsOnlyKeys(
                "id", "notificationId", "webhookId", "status", "attempts",
                "nextAttemptAt", "lastError", "createdAt", "updatedAt");
        assertThat(Instant.parse(JsonPath.read(pageBody, "$.items[0].createdAt"))).isEqualTo(tied);
        assertThat(Instant.parse(JsonPath.read(pageBody, "$.items[0].updatedAt")))
                .isEqualTo(base.plusSeconds(32));

        mockMvc.perform(get(API_PATH + "/notifications/deliveries?page=1&size=2").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) firstDelivery));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries?status=FAILED").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) thirdDelivery));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries?status=SUCCEEDED").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) secondDelivery));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries?status=PENDING").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) firstDelivery));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) otherDelivery))
                .andExpect(jsonPath("$.items[0].webhookId").value((int) otherWebhook));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries").with(auth("mgt-subject")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(get(API_PATH + "/notifications/deliveries?status=UNKNOWN").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DELIVERY_STATUS"));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries?status=failed").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DELIVERY_STATUS"));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries?page=-1").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries?size=0").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries?size=101").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/notifications/deliveries"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void processDueLeasesOutsideHttpRequestAndReleasesAfterSuccess() throws Exception {
        TestActor owner = createActor("ops-lease-success-owner");
        AtomicLong deliveryIdRef = new AtomicLong();
        AtomicReference<String> leaseOwnerDuringRequest = new AtomicReference<>();
        AtomicReference<Instant> leasedUntilDuringRequest = new AtomicReference<>();
        AtomicReference<RuntimeException> probeFailure = new AtomicReference<>();
        AtomicInteger probeUpdates = new AtomicInteger();
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            try {
                DeliveryRow inFlight = deliveryRow(deliveryIdRef.get());
                leaseOwnerDuringRequest.set(inFlight.leaseOwner());
                leasedUntilDuringRequest.set(inFlight.leasedUntil());
                probeUpdates.set(jdbcTemplate.update(
                        "update rh_notification_delivery set last_error = ? where id = ?",
                        "probe",
                        deliveryIdRef.get()));
            } catch (RuntimeException exception) {
                probeFailure.set(exception);
            }
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/leased");
        NotificationView notification = createNotification(owner, "Leased delivery");
        long deliveryId = singleDeliveryId(notification.id());
        deliveryIdRef.set(deliveryId);

        assertThat(deliveryService.processDue()).isEqualTo(1);

        assertThat(hits.get()).isEqualTo(1);
        assertThat(probeFailure.get()).isNull();
        assertThat(probeUpdates.get()).isEqualTo(1);
        assertThat(leaseOwnerDuringRequest.get()).isEqualTo("ops-instance-a");
        assertThat(leasedUntilDuringRequest.get()).isAfter(Instant.now());
        DeliveryRow delivered = deliveryRow(deliveryId);
        assertThat(delivered.status()).isEqualTo("SUCCEEDED");
        assertThat(delivered.attempts()).isEqualTo(1);
        assertThat(delivered.lastError()).isNull();
        assertThat(delivered.leaseOwner()).isNull();
        assertThat(delivered.leasedUntil()).isNull();
    }

    @Test
    void activeLeasePreventsAnotherInstanceFromClaimingUntilRequestFinishes() throws Exception {
        TestActor owner = createActor("ops-lease-contention-owner");
        CountDownLatch requestStarted = new CountDownLatch(1);
        CountDownLatch releaseResponse = new CountDownLatch(1);
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            requestStarted.countDown();
            try {
                releaseResponse.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/contention");
        NotificationView notification = createNotification(owner, "Contended delivery");
        long deliveryId = singleDeliveryId(notification.id());
        NotificationDeliveryService otherInstance =
                newDeliveryService("ops-instance-b", SIGNING_SECRET);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Integer> firstAttempt = executor.submit(deliveryService::processDue);
            assertThat(requestStarted.await(5, TimeUnit.SECONDS)).isTrue();
            DeliveryRow inFlight = deliveryRow(deliveryId);
            assertThat(inFlight.leaseOwner()).isEqualTo("ops-instance-a");
            assertThat(inFlight.leasedUntil()).isAfter(Instant.now());

            assertThat(otherInstance.processDue()).isZero();
            assertThat(hits.get()).isEqualTo(1);
            assertThat(deliveryRow(deliveryId).status()).isEqualTo("PENDING");

            releaseResponse.countDown();
            assertThat(firstAttempt.get(10, TimeUnit.SECONDS)).isEqualTo(1);
            assertThat(hits.get()).isEqualTo(1);
            DeliveryRow delivered = deliveryRow(deliveryId);
            assertThat(delivered.status()).isEqualTo("SUCCEEDED");
            assertThat(delivered.attempts()).isEqualTo(1);
            assertThat(delivered.leaseOwner()).isNull();
            assertThat(delivered.leasedUntil()).isNull();
        } finally {
            releaseResponse.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void expiredLeaseFromCrashedInstanceIsReclaimed() throws Exception {
        TestActor owner = createActor("ops-lease-expired-owner");
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/expired");
        NotificationView notification = createNotification(owner, "Expired lease delivery");
        long deliveryId = singleDeliveryId(notification.id());
        jdbcTemplate.update(
                "update rh_notification_delivery set lease_owner = ?, leased_until = ? where id = ?",
                "crashed-instance",
                toDbTime(Instant.now().plusSeconds(60)),
                deliveryId);

        assertThat(deliveryService.processDue()).isZero();
        assertThat(hits.get()).isZero();
        DeliveryRow stillLeased = deliveryRow(deliveryId);
        assertThat(stillLeased.status()).isEqualTo("PENDING");
        assertThat(stillLeased.leaseOwner()).isEqualTo("crashed-instance");
        assertThat(stillLeased.attempts()).isZero();

        jdbcTemplate.update(
                "update rh_notification_delivery set leased_until = ? where id = ?",
                toDbTime(Instant.now().minusSeconds(1)),
                deliveryId);
        assertThat(deliveryService.processDue()).isEqualTo(1);
        assertThat(hits.get()).isEqualTo(1);
        DeliveryRow reclaimed = deliveryRow(deliveryId);
        assertThat(reclaimed.status()).isEqualTo("SUCCEEDED");
        assertThat(reclaimed.attempts()).isEqualTo(1);
        assertThat(reclaimed.leaseOwner()).isNull();
        assertThat(reclaimed.leasedUntil()).isNull();
    }

    @Test
    void leaseTakenOverDuringHttpRequestIsNotOverwritten() throws Exception {
        TestActor owner = createActor("ops-lease-takeover-owner");
        AtomicLong deliveryIdRef = new AtomicLong();
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            jdbcTemplate.update(
                    "update rh_notification_delivery set lease_owner = ?, leased_until = ? where id = ?",
                    "ops-instance-takeover",
                    toDbTime(Instant.now().plusSeconds(60)),
                    deliveryIdRef.get());
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/takeover");
        NotificationView notification = createNotification(owner, "Taken over delivery");
        long deliveryId = singleDeliveryId(notification.id());
        deliveryIdRef.set(deliveryId);

        assertThat(deliveryService.processDue()).isZero();

        assertThat(hits.get()).isEqualTo(1);
        DeliveryRow row = deliveryRow(deliveryId);
        assertThat(row.status()).isEqualTo("PENDING");
        assertThat(row.attempts()).isZero();
        assertThat(row.lastError()).isNull();
        assertThat(row.leaseOwner()).isEqualTo("ops-instance-takeover");
        assertThat(row.leasedUntil()).isAfter(Instant.now());
    }

    @Test
    void failedDeliveryClearsLeaseAndRetriesThenSucceeds() throws Exception {
        TestActor owner = createActor("ops-lease-retry-owner");
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            exchange.getRequestBody().readAllBytes();
            if (hits.incrementAndGet() == 1) {
                exchange.sendResponseHeaders(500, -1);
            } else {
                exchange.sendResponseHeaders(204, -1);
            }
            exchange.close();
        });
        registerWebhook(owner, serverUrl(server) + "/retry");
        NotificationView notification = createNotification(owner, "Lease retry delivery");
        long deliveryId = singleDeliveryId(notification.id());

        assertThat(deliveryService.processDue()).isEqualTo(1);
        DeliveryRow failedAttempt = deliveryRow(deliveryId);
        assertThat(failedAttempt.status()).isEqualTo("PENDING");
        assertThat(failedAttempt.attempts()).isEqualTo(1);
        assertThat(failedAttempt.lastError()).isEqualTo("HTTP_STATUS_500");
        assertThat(failedAttempt.leaseOwner()).isNull();
        assertThat(failedAttempt.leasedUntil()).isNull();

        assertThat(deliveryService.processDue()).isEqualTo(1);
        DeliveryRow delivered = deliveryRow(deliveryId);
        assertThat(delivered.status()).isEqualTo("SUCCEEDED");
        assertThat(delivered.attempts()).isEqualTo(2);
        assertThat(delivered.lastError()).isNull();
        assertThat(delivered.leaseOwner()).isNull();
        assertThat(delivered.leasedUntil()).isNull();
        assertThat(hits.get()).isEqualTo(2);
    }

    private NotificationDeliveryService newDeliveryService(String instanceId, String signingSecret) {
        return newDeliveryService(instanceId, signingSecret, DELIVERY_LEASE_SECONDS);
    }

    private NotificationDeliveryService newDeliveryService(
            String instanceId, String signingSecret, long leaseSeconds) {
        return new NotificationDeliveryService(
                deliveryRepository,
                webhookRepository,
                notificationRepository,
                urlPolicy,
                objectMapper,
                clock,
                transactionManager,
                DELIVERY_BATCH_SIZE,
                DELIVERY_MAX_ATTEMPTS,
                0,
                leaseSeconds,
                instanceId,
                signingSecret);
    }

    private void insertOutbox(String channel, long seq, Instant createdAt) {
        jdbcTemplate.update(
                "insert into rh_realtime_signal_outbox (channel, seq, created_at) values (?, ?, ?)",
                channel,
                seq,
                OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC));
    }

    private int outboxChannelCount(String channel) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_realtime_signal_outbox where channel = ?",
                Integer.class,
                channel);
        return count == null ? 0 : count;
    }

    private void updateDelivery(
            long deliveryId,
            String status,
            int attempts,
            String lastError,
            Instant createdAt,
            Instant updatedAt) {
        jdbcTemplate.update(
                "update rh_notification_delivery set status = ?, attempts = ?, last_error = ?,"
                        + " created_at = ?, updated_at = ? where id = ?",
                status,
                attempts,
                lastError,
                toDbTime(createdAt),
                toDbTime(updatedAt),
                deliveryId);
    }

    private DeliveryRow deliveryRow(long deliveryId) {
        return jdbcTemplate.queryForObject(
                "select id, notification_id, webhook_id, status, attempts, next_attempt_at,"
                        + " last_error, lease_owner, leased_until"
                        + " from rh_notification_delivery where id = ?",
                (resultSet, rowNumber) -> {
                    OffsetDateTime leasedUntil =
                            resultSet.getObject("leased_until", OffsetDateTime.class);
                    return new DeliveryRow(
                            resultSet.getLong("id"),
                            resultSet.getLong("notification_id"),
                            resultSet.getLong("webhook_id"),
                            resultSet.getString("status"),
                            resultSet.getInt("attempts"),
                            resultSet.getObject("next_attempt_at", OffsetDateTime.class).toInstant(),
                            resultSet.getString("last_error"),
                            resultSet.getString("lease_owner"),
                            leasedUntil == null ? null : leasedUntil.toInstant());
                },
                deliveryId);
    }

    private long registerWebhook(TestActor actor, String url) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/notifications/webhooks")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateWebhookBody(url))))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private NotificationView createNotification(TestActor actor, String title) {
        return notificationService.create(new CreateNotificationCommand(
                actor.userId(),
                "DIRECT_TEST",
                title,
                title + " body",
                "TASK",
                "42",
                "ops-hardening-" + UUID.randomUUID()));
    }

    private long singleDeliveryId(long notificationId) {
        List<Long> ids = jdbcTemplate.queryForList(
                "select id from rh_notification_delivery where notification_id = ? order by id",
                Long.class,
                notificationId);
        assertThat(ids).hasSize(1);
        return ids.getFirst();
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(userId.longValue(), caller);
    }

    private HttpServer startServer(HttpHandler handler) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", handler);
        server.start();
        servers.add(server);
        return server;
    }

    private static String serverUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static OffsetDateTime toDbTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static String hmacSha256Hex(String secret, byte[] payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload));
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
            String lastError,
            String leaseOwner,
            Instant leasedUntil) {
    }
}

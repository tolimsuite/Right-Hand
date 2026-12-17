package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.communal.event.ImageGenerationFailedEvent;
import com.righthand.generation.service.task.ImageGenerationDispatcher;
import com.righthand.generation.service.task.ImageGenerationRecoveryService;
import com.righthand.model.entity.model.AiModelEntity;
import com.righthand.model.repository.model.AiModelRepository;
import com.righthand.model.entity.provider.ModelProviderEntity;
import com.righthand.model.repository.provider.ModelProviderRepository;
import com.righthand.notification.service.notification.CreateNotificationCommand;
import com.righthand.notification.service.notification.NotificationService;
import com.righthand.notification.service.notification.NotificationView;
import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(NotificationIntegrationTest.TestProviderConfiguration.class)
class NotificationIntegrationTest {
    private static final String SUCCESS_URL = "https://cdn.example.test/notification-generated.png";
    private static final long MISSING_USER_ID = Long.MAX_VALUE;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private ImageGenerationDispatcher dispatcher;

    @Autowired
    private ImageGenerationRecoveryService recoveryService;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void directNotificationCreationIsIdempotentPerUserAndDedupeKey() throws Exception {
        TestActor owner = createActor("notification-direct-owner");
        TestActor other = createActor("notification-direct-other");
        String dedupeKey = "direct-" + UUID.randomUUID();

        NotificationView first = notificationService.create(new CreateNotificationCommand(
                owner.userId(), "DIRECT_TEST", "First title", "First body", "TASK", "42", dedupeKey));
        assertThat(first.id()).isPositive();
        assertThat(first.readAt()).isNull();
        assertThat(first.createdAt()).isNotNull();

        NotificationView replay = notificationService.create(new CreateNotificationCommand(
                owner.userId(), "DIRECT_TEST", "Second title", "Second body", "TASK", "42", dedupeKey));
        assertThat(replay.id()).isEqualTo(first.id());
        assertThat(replay.title()).isEqualTo("First title");
        assertThat(replay.body()).isEqualTo("First body");
        assertThat(notificationCount(owner.userId())).isEqualTo(1);

        NotificationView otherUser = notificationService.create(new CreateNotificationCommand(
                other.userId(), "DIRECT_TEST", "Other title", "Other body", "TASK", "42", dedupeKey));
        assertThat(otherUser.id()).isNotEqualTo(first.id());
        assertThat(notificationCount(other.userId())).isEqualTo(1);

        MvcResult page = mockMvc.perform(get(API_PATH + "/notifications").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) first.id()))
                .andExpect(jsonPath("$.items[0].type").value("DIRECT_TEST"))
                .andExpect(jsonPath("$.items[0].title").value("First title"))
                .andExpect(jsonPath("$.items[0].body").value("First body"))
                .andExpect(jsonPath("$.items[0].resourceType").value("TASK"))
                .andExpect(jsonPath("$.items[0].resourceId").value("42"))
                .andExpect(jsonPath("$.items[0].createdAt").isNotEmpty())
                .andReturn();
        assertThat((Object) JsonPath.read(page.getResponse().getContentAsString(), "$.items[0].readAt"))
                .isNull();
    }

    @Test
    void generationEventsCreateSafeIdempotentNotificationsAfterCommit() throws Exception {
        TestActor actor = createActor("notification-events");
        long succeededTaskId = 8_100_001L;
        long failedTaskId = 8_100_002L;
        String secretMessage = "PROVIDER_MESSAGE_MUST_NOT_LEAK_" + UUID.randomUUID();

        ImageGenerationCompletedEvent completed = new ImageGenerationCompletedEvent(
                succeededTaskId, actor.userId(), null, null, 501L, SUCCESS_URL);
        publishInTransaction(completed, completed);

        mockMvc.perform(get(API_PATH + "/notifications").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("IMAGE_GENERATION_SUCCEEDED"))
                .andExpect(jsonPath("$.items[0].title").value("Image generation completed"))
                .andExpect(jsonPath("$.items[0].body").value(
                        "Image generation task " + succeededTaskId + " completed successfully."))
                .andExpect(jsonPath("$.items[0].resourceType").value("IMAGE_GENERATION_TASK"))
                .andExpect(jsonPath("$.items[0].resourceId").value(Long.toString(succeededTaskId)));

        publishInTransaction(completed);
        assertThat(notificationCount(actor.userId())).isEqualTo(1);

        ImageGenerationFailedEvent failed = new ImageGenerationFailedEvent(
                failedTaskId,
                actor.userId(),
                "PROVIDER_REJECTED",
                secretMessage,
                Instant.parse("2026-01-01T00:00:00Z"));
        publishInTransaction(failed, failed);

        MvcResult page = mockMvc.perform(get(API_PATH + "/notifications").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].type").value("IMAGE_GENERATION_FAILED"))
                .andExpect(jsonPath("$.items[0].title").value("Image generation failed"))
                .andExpect(jsonPath("$.items[0].body").value(
                        "Image generation task " + failedTaskId
                                + " failed with error code PROVIDER_REJECTED."))
                .andExpect(jsonPath("$.items[0].resourceId").value(Long.toString(failedTaskId)))
                .andExpect(jsonPath("$.items[1].type").value("IMAGE_GENERATION_SUCCEEDED"))
                .andReturn();
        assertThat(page.getResponse().getContentAsString()).doesNotContain(secretMessage);
        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2));
    }

    @Test
    void concurrentCreationKeepsOneNotificationPerUserAndDedupeKey() throws Exception {
        TestActor actor = createActor("notification-concurrent");
        String dedupeKey = "concurrent-" + UUID.randomUUID();
        int creators = 4;
        ExecutorService executor = Executors.newFixedThreadPool(creators);
        CountDownLatch ready = new CountDownLatch(creators);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<NotificationView>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < creators; index++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return notificationService.create(new CreateNotificationCommand(
                            actor.userId(),
                            "DIRECT_TEST",
                            "Concurrent title",
                            "Concurrent body",
                            "TASK",
                            "42",
                            dedupeKey));
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Long> ids = new ArrayList<>();
            for (Future<NotificationView> future : futures) {
                ids.add(future.get(10, TimeUnit.SECONDS).id());
            }
            assertThat(ids).containsOnly(ids.getFirst());
        } finally {
            executor.shutdownNow();
        }
        assertThat(notificationCount(actor.userId())).isEqualTo(1);
    }

    @Test
    void ownersCanPageListAndMarkOnlyTheirNotificationsRead() throws Exception {
        TestActor owner = createActor("notification-owner");
        TestActor other = createActor("notification-other");
        NotificationView first = createDirectNotification(owner, "First");
        NotificationView second = createDirectNotification(owner, "Second");
        NotificationView third = createDirectNotification(owner, "Third");
        NotificationView otherNotification = createDirectNotification(other, "Other");

        mockMvc.perform(get(API_PATH + "/notifications?page=0&size=2").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value((int) third.id()))
                .andExpect(jsonPath("$.items[1].id").value((int) second.id()));
        mockMvc.perform(get(API_PATH + "/notifications?page=1&size=2").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) first.id()));
        mockMvc.perform(get(API_PATH + "/notifications?page=2&size=2").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get(API_PATH + "/notifications?page=-1&size=20").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/notifications?page=0&size=0").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/notifications?page=0&size=101").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));

        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3));

        MvcResult read = mockMvc.perform(post(API_PATH + "/notifications/{id}/read", second.id())
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) second.id()))
                .andExpect(jsonPath("$.readAt").isNotEmpty())
                .andReturn();
        String readAt = JsonPath.read(read.getResponse().getContentAsString(), "$.readAt");
        mockMvc.perform(post(API_PATH + "/notifications/{id}/read", second.id()).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").value(readAt));
        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2));

        mockMvc.perform(get(API_PATH + "/notifications").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) otherNotification.id()));
        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(post(API_PATH + "/notifications/{id}/read", third.id()).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_ACCESS_DENIED"));
        mockMvc.perform(post(API_PATH + "/notifications/999999999999/read").with(other.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/notifications/{id}/read", third.id()).with(auth("mgt-subject")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_ACCESS_DENIED"));
        MvcResult mgtPage = mockMvc.perform(get(API_PATH + "/notifications?page=0&size=100")
                        .with(auth("mgt-subject")))
                .andExpect(status().isOk())
                .andReturn();
        List<Number> mgtIds = JsonPath.read(
                mgtPage.getResponse().getContentAsString(), "$.items[*].id");
        assertThat(mgtIds.stream().map(Number::longValue).toList())
                .doesNotContain(first.id(), second.id(), third.id(), otherNotification.id());
        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2));
    }

    @Test
    void notificationEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get(API_PATH + "/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get(API_PATH + "/notifications/unread-count"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post(API_PATH + "/notifications/1/read"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void successfulGenerationCreatesSingleSafeSuccessNotification() throws Exception {
        TestActor actor = createGenerationActor("notification-flow-success");
        fundAccount(actor.userId(), "100.0000");
        ModelDefinition model = createModel("test-notification-success", "25.0000");
        String prompt = "Confidential lighthouse prompt " + UUID.randomUUID();
        long taskId = submitTask(actor, model.modelCode(), prompt);

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        MvcResult page = mockMvc.perform(get(API_PATH + "/notifications").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("IMAGE_GENERATION_SUCCEEDED"))
                .andExpect(jsonPath("$.items[0].title").value("Image generation completed"))
                .andExpect(jsonPath("$.items[0].body").value(
                        "Image generation task " + taskId + " completed successfully."))
                .andExpect(jsonPath("$.items[0].resourceType").value("IMAGE_GENERATION_TASK"))
                .andExpect(jsonPath("$.items[0].resourceId").value(Long.toString(taskId)))
                .andReturn();
        assertThat(page.getResponse().getContentAsString()).doesNotContain(prompt);
        assertThat((Object) JsonPath.read(page.getResponse().getContentAsString(), "$.items[0].readAt"))
                .isNull();
        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));

        publishInTransaction(new ImageGenerationCompletedEvent(
                taskId, actor.userId(), null, null, 502L, SUCCESS_URL));
        assertThat(notificationCount(actor.userId())).isEqualTo(1);
        assertThat(dispatcher.dispatchTask(taskId)).isFalse();
        assertThat(notificationCount(actor.userId())).isEqualTo(1);
    }

    @Test
    void nonRetryableGenerationFailureCreatesSingleSafeFailureNotification() throws Exception {
        TestActor actor = createGenerationActor("notification-flow-rejected");
        fundAccount(actor.userId(), "40.0000");
        ModelDefinition model = createModel("test-notification-rejected", "10.0000");
        String prompt = "Secret rejected prompt " + UUID.randomUUID();
        long taskId = submitTask(actor, model.modelCode(), prompt);

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_PROVIDER_REJECTED"));

        MvcResult page = mockMvc.perform(get(API_PATH + "/notifications").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("IMAGE_GENERATION_FAILED"))
                .andExpect(jsonPath("$.items[0].title").value("Image generation failed"))
                .andExpect(jsonPath("$.items[0].body").value(
                        "Image generation task " + taskId
                                + " failed with error code TEST_PROVIDER_REJECTED."))
                .andExpect(jsonPath("$.items[0].resourceType").value("IMAGE_GENERATION_TASK"))
                .andExpect(jsonPath("$.items[0].resourceId").value(Long.toString(taskId)))
                .andReturn();
        assertThat(page.getResponse().getContentAsString()).doesNotContain(prompt);
        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));

        assertThat(dispatcher.dispatchTask(taskId)).isFalse();
        assertThat(notificationCount(actor.userId())).isEqualTo(1);
    }

    @Test
    void retryScheduledGenerationCreatesNotificationOnlyWhenRetriesExhausted() throws Exception {
        TestActor actor = createGenerationActor("notification-flow-retry");
        fundAccount(actor.userId(), "40.0000");
        ModelDefinition model = createModel("test-notification-retryable", "10.0000");
        String prompt = "Retry prompt " + UUID.randomUUID();
        long taskId = submitTask(actor, model.modelCode(), prompt);

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.attemptCount").value(1));
        assertThat(notificationCount(actor.userId())).isZero();
        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.attemptCount").value(2));
        assertThat(notificationCount(actor.userId())).isZero();

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("TEST_PROVIDER_UNAVAILABLE"))
                .andExpect(jsonPath("$.attemptCount").value(3));
        assertThat(notificationCount(actor.userId())).isEqualTo(1);
        mockMvc.perform(get(API_PATH + "/notifications").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("IMAGE_GENERATION_FAILED"))
                .andExpect(jsonPath("$.items[0].body").value(
                        "Image generation task " + taskId
                                + " failed with error code TEST_PROVIDER_UNAVAILABLE."));

        assertThat(dispatcher.dispatchTask(taskId)).isFalse();
        assertThat(notificationCount(actor.userId())).isEqualTo(1);
    }

    @Test
    void recoveryTimeoutCreatesSingleSafeFailureNotification() throws Exception {
        TestActor actor = createGenerationActor("notification-flow-recovery");
        fundAccount(actor.userId(), "100.0000");
        ModelDefinition model = createModel("test-notification-recovery", "25.0000");
        String prompt = "Timed out prompt " + UUID.randomUUID();
        long taskId = submitTask(actor, model.modelCode(), prompt);

        int updated = jdbcTemplate.update(
                "update rh_image_generation_task set status = 'PROCESSING', attempt_count = 1, "
                        + "next_attempt_at = null, updated_at = ? where id = ?",
                toDbTime(Instant.now().minusSeconds(3600)),
                taskId);
        assertThat(updated).isEqualTo(1);

        assertThat(recoveryService.recoverTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.errorCode").value("GENERATION_TIMEOUT"));

        MvcResult page = mockMvc.perform(get(API_PATH + "/notifications").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("IMAGE_GENERATION_FAILED"))
                .andExpect(jsonPath("$.items[0].body").value(
                        "Image generation task " + taskId
                                + " failed with error code GENERATION_TIMEOUT."))
                .andReturn();
        assertThat(page.getResponse().getContentAsString()).doesNotContain(prompt);

        assertThat(recoveryService.recoverTask(taskId)).isFalse();
        assertThat(notificationCount(actor.userId())).isEqualTo(1);
    }

    @Test
    void notificationFailureDoesNotFailTheCommittingTransaction() throws Exception {
        TestActor actor = createActor("notification-failure-isolation");
        long badTaskId = 8_200_001L;
        long goodTaskId = 8_200_002L;

        publishInTransaction(
                new ImageGenerationCompletedEvent(
                        badTaskId, MISSING_USER_ID, null, null, 601L, SUCCESS_URL),
                new ImageGenerationCompletedEvent(
                        goodTaskId, actor.userId(), null, null, 602L, SUCCESS_URL));

        assertThat(notificationCount(actor.userId())).isEqualTo(1);
        Integer invalidUserRows = jdbcTemplate.queryForObject(
                "select count(*) from rh_notification where user_id = ?",
                Integer.class,
                MISSING_USER_ID);
        assertThat(invalidUserRows).isZero();
        mockMvc.perform(get(API_PATH + "/notifications").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("IMAGE_GENERATION_SUCCEEDED"))
                .andExpect(jsonPath("$.items[0].resourceId").value(Long.toString(goodTaskId)));
    }

    private NotificationView createDirectNotification(TestActor actor, String title) {
        return notificationService.create(new CreateNotificationCommand(
                actor.userId(),
                "DIRECT_TEST",
                title,
                title + " body",
                "TASK",
                "42",
                "direct-" + UUID.randomUUID()));
    }

    private void publishInTransaction(Object... events) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (Object event : events) {
                eventPublisher.publishEvent(event);
            }
        });
    }

    private int notificationCount(long userId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from rh_notification where user_id = ?", Integer.class, userId);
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

    private TestActor createGenerationActor(String prefix) throws Exception {
        TestActor actor = createActor(
                prefix, "billing:read", "generation:submit", "generation:read");
        mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller()))
                .andExpect(status().isOk());
        return actor;
    }

    private void fundAccount(long userId, String amount) {
        int updated = jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal(amount),
                userId);
        assertThat(updated).isEqualTo(1);
    }

    private long submitTask(TestActor actor, String modelCode, String prompt) throws Exception {
        String body = "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"" + prompt + "\","
                + "\"size\":\"1024x1024\",\"idempotencyKey\":\"idem-" + UUID.randomUUID() + "\"}";
        MvcResult created = mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        return readLong(created.getResponse().getContentAsString(), "$.id");
    }

    private ModelDefinition createModel(String protocol, String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Notification test provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Notification test image model",
                "IMAGE",
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private static OffsetDateTime toDbTime(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(long userId, RequestPostProcessor caller) {
    }

    private record ModelDefinition(String modelCode) {
    }

    @TestConfiguration
    static class TestProviderConfiguration {
        @Bean
        ImageProviderClient notificationSuccessImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return "test-notification-success";
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    return new ImageProviderResult(SUCCESS_URL);
                }
            };
        }

        @Bean
        ImageProviderClient notificationRejectedImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return "test-notification-rejected";
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    throw new ImageProviderException(
                            "TEST_PROVIDER_REJECTED", "Provider rejected prompt: " + request.prompt());
                }
            };
        }

        @Bean
        ImageProviderClient notificationRetryableImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return "test-notification-retryable";
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    throw new ImageProviderException(
                            "TEST_PROVIDER_UNAVAILABLE",
                            "Test provider is temporarily unavailable.",
                            true);
                }
            };
        }
    }
}

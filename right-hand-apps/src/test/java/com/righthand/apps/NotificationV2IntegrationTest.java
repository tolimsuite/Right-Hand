package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static com.righthand.apps.TestAuth.mgtAuth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.notification.service.notification.CreateNotificationCommand;
import com.righthand.notification.service.campaign.NotificationCampaignService;
import com.righthand.notification.service.notification.NotificationService;
import com.righthand.notification.service.notification.NotificationView;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationV2IntegrationTest {
    private static final String MANAGE = "notification:manage";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationCampaignService campaignService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void userCanReadOwnNotificationDetailAndMarkAllRead() throws Exception {
        String ownerSubject = unique("notification-v2-owner");
        String otherSubject = unique("notification-v2-other");
        long ownerId = ensureUser(ownerSubject);
        long otherId = ensureUser(otherSubject);
        NotificationView first = directNotification(ownerId, "First title");
        NotificationView second = directNotification(ownerId, "Second title");
        NotificationView other = directNotification(otherId, "Other title");

        mockMvc.perform(get(API_PATH + "/notifications/{id}", first.id()).with(auth(ownerSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) first.id()))
                .andExpect(jsonPath("$.title").value("First title"))
                .andExpect(jsonPath("$.body").value("Body First title"))
                .andExpect(jsonPath("$.readAt").doesNotExist());
        mockMvc.perform(get(API_PATH + "/notifications/{id}", first.id()).with(auth(otherSubject)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_ACCESS_DENIED"));
        mockMvc.perform(get(API_PATH + "/notifications/{id}", Long.MAX_VALUE).with(auth(ownerSubject)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));

        mockMvc.perform(post(API_PATH + "/notifications/read-all").with(auth(ownerSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedCount").value(2))
                .andExpect(jsonPath("$.unreadCount").value(0));
        mockMvc.perform(post(API_PATH + "/notifications/read-all").with(auth(ownerSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedCount").value(0))
                .andExpect(jsonPath("$.unreadCount").value(0));
        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(auth(ownerSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
        mockMvc.perform(get(API_PATH + "/notifications/unread-count").with(auth(otherSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(get(API_PATH + "/notifications/{id}", second.id()).with(auth(ownerSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/notifications/{id}", other.id()).with(auth(otherSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").doesNotExist());
        Integer unread = jdbcTemplate.queryForObject(
                "select count(*) from rh_notification where user_id = ? and read_at is null",
                Integer.class,
                ownerId);
        assertThat(unread).isZero();
    }

    @Test
    void notificationPreferencesExposeDefaultsAndPersistUpdates() throws Exception {
        String subject = unique("notification-v2-preference");
        long userId = ensureUser(subject);

        MvcResult defaults = mockMvc.perform(get(API_PATH + "/notifications/preferences").with(auth(subject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferences.length()").value(3))
                .andReturn();
        Map<String, Boolean> defaultFlags = preferenceFlags(defaults);
        assertThat(defaultFlags)
                .containsEntry("IN_APP", true)
                .containsEntry("EMAIL", false)
                .containsEntry("WEBHOOK", true);
        List<Map<String, Object>> defaultItems = JsonPath.read(
                defaults.getResponse().getContentAsString(), "$.preferences");
        assertThat(defaultItems).allSatisfy(item -> assertThat(item.get("updatedAt")).isNull());

        String updateBody = objectMapper.writeValueAsString(Map.of(
                "preferences",
                List.of(
                        Map.of("channel", "WEBHOOK", "enabled", false),
                        Map.of("channel", "EMAIL", "enabled", true))));
        MvcResult updated = mockMvc.perform(put(API_PATH + "/notifications/preferences")
                        .with(auth(subject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(preferenceFlags(updated))
                .containsEntry("IN_APP", true)
                .containsEntry("EMAIL", true)
                .containsEntry("WEBHOOK", false);
        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from rh_notification_preference where user_id = ?",
                Integer.class,
                userId);
        assertThat(stored).isEqualTo(2);

        MvcResult reread = mockMvc.perform(get(API_PATH + "/notifications/preferences").with(auth(subject)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(preferenceFlags(reread))
                .containsEntry("EMAIL", true)
                .containsEntry("WEBHOOK", false);
        List<Map<String, Object>> updatedItems = JsonPath.read(
                reread.getResponse().getContentAsString(), "$.preferences");
        assertThat(updatedItems.stream()
                .filter(item -> "WEBHOOK".equals(item.get("channel")))
                .findFirst()
                .orElseThrow()
                .get("updatedAt"))
                .isNotNull();

        mockMvc.perform(put(API_PATH + "/notifications/preferences")
                        .with(auth(subject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferences\":[{\"channel\":\"IN_APP\",\"enabled\":false}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IN_APP_CHANNEL_REQUIRED"));
        mockMvc.perform(put(API_PATH + "/notifications/preferences")
                        .with(auth(subject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferences\":[{\"channel\":\"PIGEON\",\"enabled\":true}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NOTIFICATION_CHANNEL"));
        mockMvc.perform(put(API_PATH + "/notifications/preferences")
                        .with(auth(subject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferences\":[{\"channel\":\"EMAIL\",\"enabled\":true},"
                                + "{\"channel\":\"EMAIL\",\"enabled\":false}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DUPLICATE_NOTIFICATION_CHANNEL"));
    }

    @Test
    void disabledWebhookChannelStopsNewDeliveryEnqueue() throws Exception {
        String subject = unique("notification-v2-webhook-pref");
        long userId = ensureUser(subject);
        String url = "https://hooks.example.test/" + unique("hook");
        mockMvc.perform(post(API_PATH + "/notifications/webhooks")
                        .with(auth(subject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("url", url))))
                .andExpect(status().isCreated());
        mockMvc.perform(put(API_PATH + "/notifications/preferences")
                        .with(auth(subject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferences\":[{\"channel\":\"WEBHOOK\",\"enabled\":false}]}"))
                .andExpect(status().isOk());

        NotificationView muted = directNotification(userId, "Muted webhook");
        Integer mutedDeliveries = jdbcTemplate.queryForObject(
                "select count(*) from rh_notification_delivery where notification_id = ?",
                Integer.class,
                muted.id());
        assertThat(mutedDeliveries).isZero();

        mockMvc.perform(put(API_PATH + "/notifications/preferences")
                        .with(auth(subject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferences\":[{\"channel\":\"WEBHOOK\",\"enabled\":true}]}"))
                .andExpect(status().isOk());
        NotificationView enabled = directNotification(userId, "Enabled webhook");
        Integer enabledDeliveries = jdbcTemplate.queryForObject(
                "select count(*) from rh_notification_delivery where notification_id = ?",
                Integer.class,
                enabled.id());
        assertThat(enabledDeliveries).isEqualTo(1);
    }

    @Test
    void mgtCanSavePublishWithdrawCampaignAndPreviewRecipients() throws Exception {
        String mgtSubject = unique("notification-v2-mgt");
        String targetSubject = unique("notification-v2-target");
        String secondTargetSubject = unique("notification-v2-second-target");
        long targetId = ensureUser(targetSubject);
        long secondTargetId = ensureUser(secondTargetSubject);
        String title = unique("Campaign title");
        mockMvc.perform(post(API_PATH + "/notifications/webhooks")
                        .with(auth(targetSubject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "url", "https://hooks.example.test/" + unique("campaign-hook")))))
                .andExpect(status().isCreated());

        mockMvc.perform(get(API_PATH + "/mgt/notifications/recipients")
                        .param("keyword", targetSubject)
                        .with(auth(mgtSubject)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/mgt/notifications/recipients")
                        .param("keyword", targetSubject)
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) targetId))
                .andExpect(jsonPath("$.items[0].username").value(targetSubject));

        Map<String, Object> createBody = new LinkedHashMap<>();
        createBody.put("title", title);
        createBody.put("content", "Campaign body " + title);
        createBody.put("recipientType", "USERS");
        createBody.put("recipientUserIds", List.of(targetId, secondTargetId));

        MvcResult created = mockMvc.perform(post(API_PATH + "/mgt/notifications")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createBody)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.recipientType").value("USERS"))
                .andExpect(jsonPath("$.recipientCount").value(2))
                .andExpect(jsonPath("$.recipientUserIds.length()").value(2))
                .andExpect(jsonPath("$.publishedAt").doesNotExist())
                .andReturn();
        long campaignId = number(created, "$.id").longValue();
        long version = number(created, "$.version").longValue();

        mockMvc.perform(get(API_PATH + "/mgt/notifications/{id}", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.content").value("Campaign body " + title))
                .andExpect(jsonPath("$.version").value((int) version));
        mockMvc.perform(get(API_PATH + "/mgt/notifications")
                        .param("status", "DRAFT")
                        .param("keyword", title)
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) campaignId));

        String updatedTitle = unique("Campaign updated title");
        createBody.put("title", updatedTitle);
        MvcResult updated = mockMvc.perform(put(API_PATH + "/mgt/notifications/{id}", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(withVersion(createBody, version))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(updatedTitle))
                .andExpect(jsonPath("$.version").value((int) (version + 1)))
                .andReturn();
        version = number(updated, "$.version").longValue();
        mockMvc.perform(put(API_PATH + "/mgt/notifications/{id}", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(withVersion(createBody, version - 1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_CAMPAIGN_VERSION_CONFLICT"));

        MvcResult published = mockMvc.perform(post(API_PATH + "/mgt/notifications/{id}/publish", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + version + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty())
                .andReturn();
        version = number(published, "$.version").longValue();

        MvcResult userList = mockMvc.perform(get(API_PATH + "/notifications").with(auth(targetSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].type").value("ANNOUNCEMENT"))
                .andExpect(jsonPath("$.items[0].title").value(updatedTitle))
                .andExpect(jsonPath("$.items[0].body").value("Campaign body " + title))
                .andExpect(jsonPath("$.items[0].resourceType").value("NOTIFICATION_CAMPAIGN"))
                .andExpect(jsonPath("$.items[0].resourceId").value(Long.toString(campaignId)))
                .andReturn();
        long notificationId = number(userList, "$.items[0].id").longValue();
        mockMvc.perform(get(API_PATH + "/notifications/{id}", notificationId).with(auth(targetSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(updatedTitle));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_notification_delivery where notification_id = ?",
                Integer.class,
                notificationId)).isEqualTo(1);

        MvcResult withdrawn = mockMvc.perform(post(API_PATH + "/mgt/notifications/{id}/withdraw", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + version + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.withdrawnAt").isNotEmpty())
                .andReturn();
        version = number(withdrawn, "$.version").longValue();
        mockMvc.perform(get(API_PATH + "/notifications").with(auth(targetSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_notification_delivery where notification_id = ?",
                Integer.class,
                notificationId)).isZero();
        mockMvc.perform(get(API_PATH + "/notifications/{id}", notificationId).with(auth(targetSubject)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/mgt/notifications/{id}/withdraw", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + version + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_CAMPAIGN_STATE_CONFLICT"));
        mockMvc.perform(post(API_PATH + "/mgt/notifications/{id}/publish", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + version + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_CAMPAIGN_STATE_CONFLICT"));
        mockMvc.perform(get(API_PATH + "/mgt/notifications/{id}", Long.MAX_VALUE)
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_CAMPAIGN_NOT_FOUND"));
    }

    @Test
    void scheduledCampaignPublishesWhenDueAndCanBeRescheduledOrCancelled() throws Exception {
        String mgtSubject = unique("notification-v2-schedule-mgt");
        String targetSubject = unique("notification-v2-schedule-target");
        long targetId = ensureUser(targetSubject);
        String title = unique("Scheduled campaign");
        Instant future = Instant.now().plusSeconds(3600);

        Map<String, Object> createBody = new LinkedHashMap<>();
        createBody.put("title", title);
        createBody.put("content", "Scheduled body");
        createBody.put("recipientType", "USERS");
        createBody.put("recipientUserIds", List.of(targetId));
        createBody.put("scheduledAt", future.toString());
        MvcResult created = mockMvc.perform(post(API_PATH + "/mgt/notifications")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.scheduledAt").isNotEmpty())
                .andReturn();
        long campaignId = number(created, "$.id").longValue();
        long version = number(created, "$.version").longValue();

        MvcResult scheduled = mockMvc.perform(post(API_PATH + "/mgt/notifications/{id}/publish", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + version + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.publishedAt").doesNotExist())
                .andReturn();
        version = number(scheduled, "$.version").longValue();
        mockMvc.perform(get(API_PATH + "/notifications").with(auth(targetSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get(API_PATH + "/mgt/notifications")
                        .param("status", "SCHEDULED")
                        .param("keyword", title)
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        MvcResult cancelled = mockMvc.perform(
                        post(API_PATH + "/mgt/notifications/{id}/cancel-schedule", campaignId)
                                .with(mgtAuth(mgtSubject, MANAGE))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"expectedVersion\":" + version + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.scheduledAt").doesNotExist())
                .andReturn();
        version = number(cancelled, "$.version").longValue();
        mockMvc.perform(post(API_PATH + "/mgt/notifications/{id}/cancel-schedule", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + version + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_CAMPAIGN_STATE_CONFLICT"));

        mockMvc.perform(post(API_PATH + "/mgt/notifications/{id}/publish", campaignId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + version
                                + ",\"scheduledAt\":\"" + Instant.now().minusSeconds(60) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
        mockMvc.perform(get(API_PATH + "/notifications").with(auth(targetSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        String dueTitle = unique("Due campaign");
        Instant dueFuture = Instant.now().plusSeconds(7200);
        Map<String, Object> dueBody = new LinkedHashMap<>();
        dueBody.put("title", dueTitle);
        dueBody.put("content", "Due body");
        dueBody.put("recipientType", "USERS");
        dueBody.put("recipientUserIds", List.of(targetId));
        dueBody.put("scheduledAt", dueFuture.toString());
        MvcResult dueCreated = mockMvc.perform(post(API_PATH + "/mgt/notifications")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dueBody)))
                .andExpect(status().isCreated())
                .andReturn();
        long dueId = number(dueCreated, "$.id").longValue();
        long dueVersion = number(dueCreated, "$.version").longValue();
        mockMvc.perform(post(API_PATH + "/mgt/notifications/{id}/publish", dueId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":" + dueVersion + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SCHEDULED"));

        jdbcTemplate.update(
                "update rh_notification_campaign set scheduled_at = ? where id = ?",
                OffsetDateTime.ofInstant(Instant.now().minusSeconds(120), ZoneOffset.UTC),
                dueId);
        int publishedDue = campaignService.publishDue();
        assertThat(publishedDue).isGreaterThanOrEqualTo(1);
        mockMvc.perform(get(API_PATH + "/mgt/notifications/{id}", dueId)
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/notifications").with(auth(targetSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        assertThat(campaignService.publishDue()).isZero();
    }

    @Test
    void campaignMgtEndpointsValidateInputs() throws Exception {
        String mgtSubject = unique("notification-v2-validation-mgt");
        long someUserId = ensureUser(unique("notification-v2-validation-target"));

        mockMvc.perform(post(API_PATH + "/mgt/notifications")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\",\"content\":\"x\","
                                + "\"recipientType\":\"ALL\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post(API_PATH + "/mgt/notifications")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Title\",\"content\":\"x\","
                                + "\"recipientType\":\"EVERYONE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RECIPIENT_TYPE"));
        mockMvc.perform(post(API_PATH + "/mgt/notifications")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Title\",\"content\":\"x\","
                                + "\"recipientType\":\"USERS\",\"recipientUserIds\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RECIPIENTS_REQUIRED"));
        mockMvc.perform(post(API_PATH + "/mgt/notifications")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Title\",\"content\":\"x\","
                                + "\"recipientType\":\"USERS\","
                                + "\"recipientUserIds\":[9223372036854775807]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RECIPIENT"));
        mockMvc.perform(get(API_PATH + "/mgt/notifications")
                        .param("status", "ARCHIVED")
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NOTIFICATION_STATUS"));
        mockMvc.perform(get(API_PATH + "/mgt/notifications")
                        .param("size", "101")
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/mgt/notifications").with(auth(mgtSubject)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(API_PATH + "/mgt/notifications")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Title\",\"content\":\"x\","
                                + "\"recipientType\":\"ALL\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get(API_PATH + "/mgt/notifications").param("size", "0")
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        assertThat(someUserId).isPositive();
    }

    @Test
    void notificationAndAuditManagePermissionsAreSeededForMgtRoleOnly() throws Exception {
        Map<String, Object> notificationPermission = jdbcTemplate.queryForMap(
                "select code from rh_identity_permission where id = 85");
        Map<String, Object> auditPermission = jdbcTemplate.queryForMap(
                "select code from rh_identity_permission where id = 86");
        assertThat(notificationPermission.get("code")).isEqualTo(MANAGE);
        assertThat(auditPermission.get("code")).isEqualTo("audit:manage");
        List<String> roleCodes = jdbcTemplate.queryForList(
                "select r.code from rh_identity_role r"
                        + " join rh_identity_role_permission rp on rp.role_id = r.id"
                        + " where rp.permission_id in (85, 86)",
                String.class);
        assertThat(roleCodes).hasSize(2).containsOnly("MGT");

        MvcResult mgt = mockMvc.perform(get(API_PATH + "/identity/me").with(auth("mgt-subject")))
                .andExpect(status().isOk())
                .andReturn();
        List<String> permissions = JsonPath.read(
                mgt.getResponse().getContentAsString(), "$.permissions");
        assertThat(permissions).contains(MANAGE, "audit:manage");

        String regularSubject = unique("notification-v2-regular");
        MvcResult regular = mockMvc.perform(get(API_PATH + "/identity/me").with(auth(regularSubject)))
                .andExpect(status().isOk())
                .andReturn();
        List<String> regularPermissions = JsonPath.read(
                regular.getResponse().getContentAsString(), "$.permissions");
        assertThat(regularPermissions).doesNotContain(MANAGE, "audit:manage");
    }

    @Test
    void mgtCanManageNoticesAndUsersSeeOnlyVisibleNotices() throws Exception {
        String mgtSubject = unique("notice-v2-mgt");
        String userSubject = unique("notice-v2-user");
        ensureUser(userSubject);
        String marker = unique("notice-v2-marker");

        Map<String, Object> notice = new LinkedHashMap<>();
        notice.put("title", "Notice " + marker);
        notice.put("summary", "Notice summary");
        notice.put("content", "Notice content " + marker);
        notice.put("category", "UPDATE");
        notice.put("pinned", true);
        notice.put("sortOrder", 5);
        notice.put("status", "PUBLISHED");

        MvcResult created = mockMvc.perform(post(API_PATH + "/mgt/notices")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(notice)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty())
                .andExpect(jsonPath("$.viewCount").value(0))
                .andReturn();
        long noticeId = number(created, "$.id").longValue();

        Map<String, Object> draft = new LinkedHashMap<>(notice);
        draft.put("title", "Draft notice " + marker);
        draft.put("status", "DRAFT");
        MvcResult draftCreated = mockMvc.perform(post(API_PATH + "/mgt/notices")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").doesNotExist())
                .andReturn();
        long draftId = number(draftCreated, "$.id").longValue();

        mockMvc.perform(get(API_PATH + "/notices")
                        .param("keyword", marker)
                        .with(auth(userSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) noticeId))
                .andExpect(jsonPath("$.items[0].pinned").value(true))
                .andExpect(jsonPath("$.items[0].sortOrder").value(5));
        mockMvc.perform(get(API_PATH + "/notices/{id}", noticeId).with(auth(userSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Notice content " + marker))
                .andExpect(jsonPath("$.viewCount").value(1));
        mockMvc.perform(get(API_PATH + "/notices/{id}", noticeId).with(auth(userSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewCount").value(2));
        mockMvc.perform(get(API_PATH + "/notices/{id}", draftId).with(auth(userSubject)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTICE_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/notices"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(API_PATH + "/mgt/notices")
                        .param("keyword", marker)
                        .param("status", "PUBLISHED")
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].viewCount").value(2));
        mockMvc.perform(get(API_PATH + "/mgt/notices/{id}", draftId)
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));

        draft.put("title", "Updated notice " + marker);
        draft.put("status", "PUBLISHED");
        draft.put("endsAt", Instant.now().minusSeconds(10).toString());
        mockMvc.perform(put(API_PATH + "/mgt/notices/{id}", draftId)
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty())
                .andExpect(jsonPath("$.title").value("Updated notice " + marker));
        mockMvc.perform(get(API_PATH + "/notices/{id}", draftId).with(auth(userSubject)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(API_PATH + "/notices")
                        .param("keyword", marker)
                        .with(auth(userSubject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(delete(API_PATH + "/mgt/notices/{id}", noticeId)
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/mgt/notices/{id}", noticeId)
                        .with(mgtAuth(mgtSubject, MANAGE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTICE_NOT_FOUND"));
    }

    @Test
    void draftAllRecipientCampaignSnapshotsActiveUserCount() throws Exception {
        String mgtSubject = unique("notification-v2-all-mgt");
        ensureUser(mgtSubject);
        long activeUserCount = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_user where status = 'ACTIVE'", Long.class);

        mockMvc.perform(post(API_PATH + "/mgt/notifications")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"All users\",\"content\":\"All body\","
                                + "\"recipientType\":\"all\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.recipientType").value("ALL"))
                .andExpect(jsonPath("$.recipientCount").value((int) activeUserCount))
                .andExpect(jsonPath("$.recipientUserIds.length()").value(0))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void noticeEndpointsValidateCategoryTimeRangeAndPermission() throws Exception {
        String mgtSubject = unique("notice-v2-validation-mgt");
        String userSubject = unique("notice-v2-validation-user");
        ensureUser(userSubject);
        String valid = "{\"title\":\"Title\",\"content\":\"Content\",\"category\":\"%s\","
                + "\"status\":\"PUBLISHED\",\"startsAt\":\"%s\",\"endsAt\":\"%s\"}";

        mockMvc.perform(post(API_PATH + "/mgt/notices")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(valid, "NOPE", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NOTICE_CATEGORY"));
        mockMvc.perform(post(API_PATH + "/mgt/notices")
                        .with(mgtAuth(mgtSubject, MANAGE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(valid, "SYSTEM", "2026-01-02T00:00:00Z", "2026-01-01T00:00:00Z")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NOTICE_TIME_RANGE"));
        mockMvc.perform(post(API_PATH + "/mgt/notices")
                        .with(auth(mgtSubject))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Title\",\"content\":\"Content\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/mgt/notices").with(auth(mgtSubject)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/notices").with(auth(userSubject)))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_PATH + "/notices").param("category", "NOPE").with(auth(userSubject)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NOTICE_CATEGORY"));
        mockMvc.perform(get(API_PATH + "/notices").param("size", "101").with(auth(userSubject)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
    }

    private Map<String, Boolean> preferenceFlags(MvcResult result) throws Exception {
        List<Map<String, Object>> preferences =
                JsonPath.read(result.getResponse().getContentAsString(), "$.preferences");
        Map<String, Boolean> flags = new LinkedHashMap<>();
        for (Map<String, Object> preference : preferences) {
            flags.put((String) preference.get("channel"), (Boolean) preference.get("enabled"));
        }
        return flags;
    }

    private Map<String, Object> withVersion(Map<String, Object> body, long version) {
        Map<String, Object> updated = new LinkedHashMap<>(body);
        updated.put("expectedVersion", version);
        return updated;
    }

    private NotificationView directNotification(long userId, String title) {
        return notificationService.create(new CreateNotificationCommand(
                userId,
                "DIRECT_TEST",
                title,
                "Body " + title,
                null,
                null,
                unique("notification-v2-dedupe")));
    }

    private long ensureUser(String subject) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/identity/me").with(auth(subject)))
                .andExpect(status().isOk())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    private static Number number(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "");
    }
}

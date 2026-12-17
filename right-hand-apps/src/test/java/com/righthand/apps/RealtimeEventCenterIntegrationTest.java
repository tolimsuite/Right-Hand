package com.righthand.apps;

import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.realtime.service.hub.RealtimeChannels;
import com.righthand.realtime.service.hub.RealtimeHub;
import com.righthand.realtime.service.ticket.RealtimeTicket;
import com.righthand.realtime.service.ticket.RealtimeTicketService;
import com.righthand.realtime.service.events.UserEventService;
import com.righthand.realtime.service.events.UserEventView;
import com.righthand.support.ApiPaths;
import com.righthand.support.error.ValidationException;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = "right-hand.realtime.event-stream-heartbeat-ms=100")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RealtimeEventCenterIntegrationTest {
    private static final String EVENTS = ApiPaths.API_PATH + "/realtime/events";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserEventService userEventService;

    @Autowired
    private RealtimeTicketService ticketService;

    @Autowired
    private RealtimeHub realtimeHub;

    @Test
    void permissionSeedAndEndpointAuthoritiesAreEnforced() throws Exception {
        assertThat(jdbcTemplate.queryForObject(
                "select id from rh_identity_permission where code = 'realtime:read'", Long.class))
                .isEqualTo(100L);
        assertThat(jdbcTemplate.queryForObject(
                "select id from rh_identity_permission where code = 'realtime:write'", Long.class))
                .isEqualTo(101L);
        assertThat(permissionIdsForRole(1L)).contains(100L, 101L);
        assertThat(permissionIdsForRole(2L)).contains(100L, 101L);

        mockMvc.perform(get(EVENTS))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        TestActor noPermissions = createActor("event-no-permission");
        mockMvc.perform(get(EVENTS).with(noPermissions.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(EVENTS + "/unread-count").with(noPermissions.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(EVENTS + "/stream").with(noPermissions.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(EVENTS + "/ticket").with(noPermissions.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(EVENTS + "/read-all").with(noPermissions.caller()))
                .andExpect(status().isForbidden());

        TestActor reader = createActor("event-reader", "realtime:read");
        UserEventView readerEvent = userEventService.append(reader.userId(), "TEST_EVENT", "{\"ok\":true}");
        mockMvc.perform(get(EVENTS).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(EVENTS + "/" + readerEvent.id()).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventType").value("TEST_EVENT"));
        mockMvc.perform(get(EVENTS + "/unread-count").with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(post(EVENTS + "/" + readerEvent.id() + "/read").with(reader.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(EVENTS + "/read-all").with(reader.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(EVENTS + "/ticket").with(reader.caller()))
                .andExpect(status().isOk());

        TestActor writer = createActor("event-writer", "realtime:write");
        UserEventView writerEvent = userEventService.append(writer.userId(), "TEST_EVENT", "{}");
        mockMvc.perform(get(EVENTS).with(writer.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(EVENTS + "/ticket").with(writer.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(EVENTS + "/" + writerEvent.id() + "/read").with(writer.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").isString());
    }

    @Test
    void appendAllocatesPerUserSequenceAndListSupportsFiltersAndPagination() throws Exception {
        TestActor actor = createActor("event-list", "realtime:read", "realtime:write");
        UserEventView first = userEventService.append(
                actor.userId(), " GENERATION_COMPLETED ",
                "{\"taskId\":11,\"state\":\"done\"}");
        UserEventView second = userEventService.append(
                actor.userId(), "GENERATION_FAILED", "{\"taskId\":12}");
        UserEventView third = userEventService.append(
                actor.userId(), "STUDIO_JOB_COMPLETED", "{\"jobId\":7}");

        assertThat(first.seq()).isEqualTo(1L);
        assertThat(second.seq()).isEqualTo(2L);
        assertThat(third.seq()).isEqualTo(3L);
        assertThat(first.eventType()).isEqualTo("GENERATION_COMPLETED");
        assertThat(first.userId()).isEqualTo(actor.userId());
        assertThat(first.createdAt()).isNotNull();
        assertThat(first.readAt()).isNull();

        Map<String, Object> stored = jdbcTemplate.queryForMap(
                "select user_id, seq, event_type, payload_json, created_at, read_at"
                        + " from rh_realtime_user_event where id = ?", first.id());
        assertThat(((Number) stored.get("user_id")).longValue()).isEqualTo(actor.userId());
        assertThat(((Number) stored.get("seq")).longValue()).isEqualTo(1L);
        assertThat(stored.get("event_type")).isEqualTo("GENERATION_COMPLETED");
        assertThat(stored.get("payload_json")).isEqualTo("{\"taskId\":11,\"state\":\"done\"}");
        assertThat(stored.get("created_at")).isNotNull();
        assertThat(stored.get("read_at")).isNull();

        TestActor other = createActor("event-list-other", "realtime:read");
        UserEventView otherEvent = userEventService.append(other.userId(), "OTHER_EVENT", "{}");
        assertThat(otherEvent.seq()).isEqualTo(1L);

        MvcResult listResult = mockMvc.perform(get(EVENTS).with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, Object> listBody = JsonPath.read(
                listResult.getResponse().getContentAsString(), "$");
        assertThat(listBody).containsOnlyKeys("items", "page", "size", "total");
        assertThat(((Number) listBody.get("total")).longValue()).isEqualTo(3L);
        List<Map<String, Object>> items = JsonPath.read(
                listResult.getResponse().getContentAsString(), "$.items");
        assertThat(items).hasSize(3);
        assertThat(seqs(items)).containsExactly(3L, 2L, 1L);
        assertThat(items.getFirst()).containsOnlyKeys(
                "id", "seq", "eventType", "payload", "createdAt", "readAt");
        assertThat(items.getFirst().get("eventType")).isEqualTo("STUDIO_JOB_COMPLETED");
        assertThat(items.getFirst().get("readAt")).isNull();
        assertThat(JsonPath.<Number>read(listResult.getResponse().getContentAsString(),
                "$.items[0].payload.jobId").longValue()).isEqualTo(7L);
        assertThat(JsonPath.<Number>read(listResult.getResponse().getContentAsString(),
                "$.items[2].payload.taskId").longValue()).isEqualTo(11L);

        mockMvc.perform(get(EVENTS).param("page", "0").param("size", "2").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].seq").value(3))
                .andExpect(jsonPath("$.items[1].seq").value(2));
        mockMvc.perform(get(EVENTS).param("page", "1").param("size", "2").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].seq").value(1));
        mockMvc.perform(get(EVENTS).param("page", "2").param("size", "2").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.total").value(3));

        mockMvc.perform(get(EVENTS).param("eventType", "GENERATION_FAILED").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].seq").value(2));
        mockMvc.perform(get(EVENTS).param("eventType", "UNKNOWN_TYPE").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(post(EVENTS + "/" + second.id() + "/read").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").isString());
        mockMvc.perform(get(EVENTS).param("unreadOnly", "true").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].seq").value(3))
                .andExpect(jsonPath("$.items[1].seq").value(1));
        mockMvc.perform(get(EVENTS).param("unreadOnly", "true")
                        .param("eventType", "GENERATION_FAILED").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get(EVENTS).param("unreadOnly", "false").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));

        mockMvc.perform(get(EVENTS).param("page", "-1").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(EVENTS).param("size", "0").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(EVENTS).param("size", "101").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));

        assertValidationCode(() -> userEventService.append(actor.userId(), "  ", "{}"),
                "INVALID_USER_EVENT_TYPE");
        assertValidationCode(() -> userEventService.append(actor.userId(), "X".repeat(65), "{}"),
                "INVALID_USER_EVENT_TYPE");
        assertValidationCode(() -> userEventService.append(actor.userId(), "TYPE", "not-json"),
                "INVALID_USER_EVENT_PAYLOAD");
        assertValidationCode(() -> userEventService.append(actor.userId(), "TYPE", " "),
                "INVALID_USER_EVENT_PAYLOAD");
        assertValidationCode(() -> userEventService.append(
                        actor.userId(), "TYPE", "{\"data\":\"" + "x".repeat(65_536) + "\"}"),
                "INVALID_USER_EVENT_PAYLOAD");
        assertValidationCode(() -> userEventService.append(0, "TYPE", "{}"),
                "INVALID_USER_EVENT_RECIPIENT");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_realtime_user_event where user_id = ?",
                Integer.class, actor.userId())).isEqualTo(3);
    }

    @Test
    void readStateIsOwnerScopedIdempotentAndBulkReadAllOnlyAffectsOwnEvents() throws Exception {
        TestActor actor = createActor("event-read", "realtime:read", "realtime:write");
        TestActor other = createActor("event-read-other", "realtime:read");
        UserEventView first = userEventService.append(
                actor.userId(), "IMAGE_COMPLETED", "{\"taskId\":1}");
        UserEventView second = userEventService.append(
                actor.userId(), "STUDIO_COMPLETED", "{\"jobId\":2}");
        UserEventView otherEvent = userEventService.append(
                other.userId(), "IMAGE_COMPLETED", "{\"taskId\":3}");

        MvcResult getResult = mockMvc.perform(
                        get(EVENTS + "/" + first.id()).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(first.id()))
                .andExpect(jsonPath("$.seq").value(1))
                .andExpect(jsonPath("$.eventType").value("IMAGE_COMPLETED"))
                .andExpect(jsonPath("$.payload.taskId").value(1))
                .andReturn();
        assertThat((Object) JsonPath.read(
                getResult.getResponse().getContentAsString(), "$.readAt")).isNull();

        MvcResult marked = mockMvc.perform(
                        post(EVENTS + "/" + first.id() + "/read").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").isString())
                .andReturn();
        String readAt = JsonPath.read(
                marked.getResponse().getContentAsString(), "$.readAt");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_realtime_user_event where id = ? and read_at is not null",
                Integer.class, first.id())).isEqualTo(1);

        mockMvc.perform(post(EVENTS + "/" + first.id() + "/read").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").value(readAt));

        mockMvc.perform(get(EVENTS + "/unread-count").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(get(EVENTS + "/unread-count").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));

        mockMvc.perform(get(EVENTS + "/" + otherEvent.id()).with(actor.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_EVENT_ACCESS_DENIED"));
        mockMvc.perform(post(EVENTS + "/" + otherEvent.id() + "/read").with(actor.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_EVENT_ACCESS_DENIED"));
        mockMvc.perform(get(EVENTS + "/" + Long.MAX_VALUE).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_EVENT_NOT_FOUND"));
        mockMvc.perform(post(EVENTS + "/" + Long.MAX_VALUE + "/read").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_EVENT_NOT_FOUND"));

        mockMvc.perform(post(EVENTS + "/read-all").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedCount").value(1));
        mockMvc.perform(get(EVENTS + "/unread-count").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_realtime_user_event where id = ? and read_at is not null",
                Integer.class, second.id())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_realtime_user_event where id = ? and read_at is null",
                Integer.class, otherEvent.id())).isEqualTo(1);
        mockMvc.perform(post(EVENTS + "/read-all").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedCount").value(0));
    }

    @Test
    void eventStreamReplaysPersistedEventsWakesOnCommitAndSendsHeartbeats() throws Exception {
        TestActor actor = createActor("event-stream", "realtime:read");
        UserEventView first = userEventService.append(
                actor.userId(), "STUDIO_JOB_COMPLETED", "{\"jobId\":5}");
        UserEventView second = userEventService.append(
                actor.userId(), "GENERATION_COMPLETED", "{\"taskId\":6}");
        String channel = RealtimeChannels.user(actor.userId());
        assertThat(channel).isEqualTo("user:" + actor.userId());
        assertThat(realtimeHub.subscriberCount(channel)).isZero();

        MvcResult stream = openStream(actor.caller(), "0", null);
        try {
            awaitFrames(stream, frames -> assertThat(eventFrames(frames))
                    .extracting(SseFrame::id).containsExactly("1", "2"));
            assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);
            List<SseFrame> eventFrames = eventFrames(sseFrames(stream));
            SseFrame lastEvent = eventFrames.getLast();
            assertThat(lastEvent.event()).isNull();
            Map<String, Object> payload = JsonPath.read(lastEvent.data(), "$");
            assertThat(payload).containsOnlyKeys(
                    "id", "seq", "eventType", "payload", "createdAt", "readAt");
            assertThat(((Number) payload.get("id")).longValue()).isEqualTo(second.id());
            assertThat(((Number) payload.get("seq")).longValue()).isEqualTo(2L);
            assertThat(payload.get("eventType")).isEqualTo("GENERATION_COMPLETED");
            assertThat(JsonPath.<Number>read(lastEvent.data(), "$.payload.taskId").longValue())
                    .isEqualTo(6L);
            assertThat(payload.get("readAt")).isNull();
            assertThat(Instant.parse((String) payload.get("createdAt"))).isNotNull();

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                List<SseFrame> frames = sseFrames(stream);
                assertThat(frames).anyMatch(frame -> "heartbeat".equals(frame.event()));
                SseFrame heartbeat = frames.stream()
                        .filter(frame -> "heartbeat".equals(frame.event()))
                        .findFirst()
                        .orElseThrow();
                assertThat(heartbeat.id()).isNull();
                assertThat(Instant.parse(JsonPath.<String>read(heartbeat.data(), "$.at")))
                        .isNotNull();
            });

            UserEventView third = userEventService.append(
                    actor.userId(), "GENERATION_FAILED", "{\"taskId\":7}");
            assertThat(third.seq()).isEqualTo(3L);
            awaitFrames(stream, frames -> assertThat(eventFrames(frames))
                    .extracting(SseFrame::id).containsExactly("1", "2", "3"));

            TestActor other = createActor("event-stream-other", "realtime:read");
            userEventService.append(other.userId(), "OTHER_EVENT", "{}");
            awaitFrames(stream, frames -> assertThat(eventFrames(frames))
                    .extracting(SseFrame::id).containsExactly("1", "2", "3"));
        } finally {
            completeStream(stream);
        }
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());

        MvcResult queryResumed = openStream(actor.caller(), "1", null);
        try {
            awaitFrames(queryResumed, frames -> assertThat(eventFrames(frames))
                    .extracting(SseFrame::id).containsExactly("2", "3"));
        } finally {
            completeStream(queryResumed);
        }

        MvcResult headerResumed = openStream(actor.caller(), "0", "2");
        try {
            awaitFrames(headerResumed, frames -> assertThat(eventFrames(frames))
                    .extracting(SseFrame::id).containsExactly("3"));
        } finally {
            completeStream(headerResumed);
        }

        mockMvc.perform(get(EVENTS + "/stream").param("afterSeq", "-1").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_AFTER_SEQ"));
        mockMvc.perform(get(EVENTS + "/stream").with(actor.caller())
                        .header("Last-Event-ID", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
        mockMvc.perform(get(EVENTS + "/stream").with(actor.caller())
                        .header("Last-Event-ID", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LAST_EVENT_ID"));
    }

    @Test
    void eventStreamSubscriptionsAreRemovedOnTimeoutAndError() throws Exception {
        TestActor actor = createActor("event-stream-cleanup", "realtime:read");
        userEventService.append(actor.userId(), "CLEANUP_EVENT", "{}");
        String channel = RealtimeChannels.user(actor.userId());

        MvcResult timedOut = openStream(actor.caller(), "0", null);
        try {
            awaitFrames(timedOut, frames ->
                    assertThat(eventFrames(frames)).extracting(SseFrame::id).containsExactly("1"));
            assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);
            MockAsyncContext asyncContext =
                    (MockAsyncContext) timedOut.getRequest().getAsyncContext();
            for (AsyncListener listener : List.copyOf(asyncContext.getListeners())) {
                listener.onTimeout(new AsyncEvent(asyncContext));
            }
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());
        } finally {
            completeStream(timedOut);
        }

        MvcResult failed = openStream(actor.caller(), "0", null);
        try {
            awaitFrames(failed, frames ->
                    assertThat(eventFrames(frames)).extracting(SseFrame::id).containsExactly("1"));
            assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);
            MockAsyncContext asyncContext =
                    (MockAsyncContext) failed.getRequest().getAsyncContext();
            for (AsyncListener listener : List.copyOf(asyncContext.getListeners())) {
                listener.onError(new AsyncEvent(asyncContext, new IOException("client disconnected")));
            }
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());
        } finally {
            completeStream(failed);
        }
    }

    @Test
    void ticketEndpointIssuesOneTimeUserChannelTicketAndChannelsKeepOldNames() throws Exception {
        TestActor actor = createActor("event-ticket", "realtime:read");
        int ticketsBefore = ticketService.activeTicketCount();

        MvcResult result = mockMvc.perform(post(EVENTS + "/ticket").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.ticket").isString())
                .andExpect(jsonPath("$.expiresAt").isString())
                .andExpect(jsonPath("$.channel").value(RealtimeChannels.user(actor.userId())))
                .andReturn();
        Map<String, Object> body = JsonPath.read(
                result.getResponse().getContentAsString(), "$");
        assertThat(body).containsOnlyKeys("ticket", "expiresAt", "channel");
        assertThat(Instant.parse((String) body.get("expiresAt"))).isAfter(Instant.now());
        RealtimeTicket ticket = ticketService.consume((String) body.get("ticket")).orElseThrow();
        assertThat(ticket.channel()).isEqualTo(RealtimeChannels.user(actor.userId()));
        assertThat(ticketService.consume(ticket.ticket())).isEmpty();
        assertThat(ticketService.activeTicketCount()).isEqualTo(ticketsBefore);

        assertThat(RealtimeChannels.user(5)).isEqualTo("user:5");
        assertThat(RealtimeChannels.assistantSession(7)).isEqualTo("assistant-session:7");
        assertThat(RealtimeChannels.skillRun(9)).isEqualTo("skill-run:9");
        assertThat(RealtimeChannels.workspace(3)).isEqualTo("workspace:3");
        assertThat(RealtimeChannels.imageGeneration(4)).isEqualTo("image-generation:4");
    }

    private List<Long> permissionIdsForRole(long roleId) {
        return jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = ? order by permission_id",
                Long.class,
                roleId);
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(ApiPaths.API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = ((Number) JsonPath.read(
                me.getResponse().getContentAsString(), "$.id")).longValue();
        return new TestActor(caller, subject, userId);
    }

    private MvcResult openStream(
            RequestPostProcessor caller, String afterSeq, String lastEventId) throws Exception {
        MockHttpServletRequestBuilder request = get(EVENTS + "/stream")
                .with(caller)
                .accept(MediaType.TEXT_EVENT_STREAM);
        if (afterSeq != null) {
            request.param("afterSeq", afterSeq);
        }
        if (lastEventId != null) {
            request.header("Last-Event-ID", lastEventId);
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    private static void completeStream(MvcResult result) {
        if (result.getRequest().isAsyncStarted()) {
            result.getRequest().getAsyncContext().complete();
        }
    }

    private static void awaitFrames(MvcResult result, Consumer<List<SseFrame>> assertions) {
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertions.accept(sseFrames(result)));
    }

    private static List<SseFrame> sseFrames(MvcResult result) {
        String content = new String(
                result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        List<SseFrame> frames = new ArrayList<>();
        for (String block : content.split("\n\n")) {
            if (block.isBlank()) {
                continue;
            }
            String id = null;
            String event = null;
            StringBuilder data = new StringBuilder();
            for (String line : block.split("\n")) {
                if (line.startsWith("id:")) {
                    id = line.substring(3).trim();
                } else if (line.startsWith("event:")) {
                    event = line.substring(6).trim();
                } else if (line.startsWith("data:")) {
                    String value = line.substring(5);
                    if (value.startsWith(" ")) {
                        value = value.substring(1);
                    }
                    if (data.length() > 0) {
                        data.append('\n');
                    }
                    data.append(value);
                }
            }
            if (id != null || event != null || data.length() > 0) {
                frames.add(new SseFrame(id, event, data.toString()));
            }
        }
        return frames;
    }

    private static List<SseFrame> eventFrames(List<SseFrame> frames) {
        return frames.stream().filter(frame -> frame.id() != null).toList();
    }

    private static List<Long> seqs(List<Map<String, Object>> items) {
        return items.stream()
                .map(item -> ((Number) item.get("seq")).longValue())
                .toList();
    }

    private static void assertValidationCode(
            org.assertj.core.api.ThrowableAssert.ThrowingCallable callable, String code) {
        Throwable thrown = catchThrowable(callable);
        assertThat(thrown).isInstanceOf(ValidationException.class);
        assertThat(((ValidationException) thrown).code()).isEqualTo(code);
    }

    private record TestActor(RequestPostProcessor caller, String subject, long userId) {
    }

    private record SseFrame(String id, String event, String data) {
    }
}

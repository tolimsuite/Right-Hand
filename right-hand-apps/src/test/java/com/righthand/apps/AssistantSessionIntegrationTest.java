package com.righthand.apps;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.apps.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.assistant.service.session.AssistantMessageView;
import com.righthand.assistant.service.session.AssistantService;
import com.righthand.identity.domain.LocalPrincipal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssistantSessionIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AssistantService assistantService;

    @Test
    void assistantPermissionsAreSeededForUserAndMgtRoles() throws Exception {
        Map<String, Object> read = jdbcTemplate.queryForMap(
                "select id from rh_identity_permission where code = 'assistant:read'");
        Map<String, Object> write = jdbcTemplate.queryForMap(
                "select id from rh_identity_permission where code = 'assistant:write'");
        assertThat(((Number) read.get("id")).longValue()).isEqualTo(9L);
        assertThat(((Number) write.get("id")).longValue()).isEqualTo(10L);
        assertThat(permissionIdsForRole(1L)).contains(9L, 10L);
        assertThat(permissionIdsForRole(2L)).contains(9L, 10L);

        TestActor user = createActor("assistant-permissions-user", "assistant:read", "assistant:write");
        MvcResult userMe = mockMvc.perform(get(API_PATH + "/identity/me").with(user.caller()))
                .andExpect(status().isOk())
                .andReturn();
        List<String> userPermissions = JsonPath.read(userMe.getResponse().getContentAsString(), "$.permissions");
        assertThat(userPermissions).contains("assistant:read", "assistant:write");

        TestActor mgt = createMgt("assistant:read", "assistant:write");
        MvcResult mgtMe = mockMvc.perform(get(API_PATH + "/identity/me").with(mgt.caller()))
                .andExpect(status().isOk())
                .andReturn();
        List<String> mgtRoles = JsonPath.read(mgtMe.getResponse().getContentAsString(), "$.roles");
        List<String> mgtPermissions = JsonPath.read(mgtMe.getResponse().getContentAsString(), "$.permissions");
        assertThat(mgtRoles).contains("MGT");
        assertThat(mgtPermissions).contains("assistant:read", "assistant:write");
    }

    @Test
    void requestsRequireAssistantPermissions() throws Exception {
        mockMvc.perform(get(API_PATH + "/assistant/sessions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(auth("assistant-no-permission-" + UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"No permission\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        TestActor reader = createActor("assistant-reader", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/sessions").with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Not allowed\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        TestActor writer = createActor("assistant-writer", "assistant:write");
        mockMvc.perform(get(API_PATH + "/assistant/sessions").with(writer.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(writer.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Allowed\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void ownerCanCreateListAndReadSessions() throws Exception {
        TestActor owner = createActor("assistant-session-owner", "assistant:read", "assistant:write");

        mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("title"));

        MvcResult firstCreated = mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"  Design review  \"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.title").value("Design review"))
                .andExpect(jsonPath("$.ownerUserId").value((int) owner.userId()))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn();
        long firstId = readLong(firstCreated.getResponse().getContentAsString(), "$.id");
        assertThat(firstCreated.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/assistant/sessions/" + firstId);

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}", firstId).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) firstId))
                .andExpect(jsonPath("$.title").value("Design review"));

        MvcResult secondCreated = mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Second session\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long secondId = readLong(secondCreated.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get(API_PATH + "/assistant/sessions?page=0&size=1").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) secondId));

        mockMvc.perform(get(API_PATH + "/assistant/sessions?page=1&size=1").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) firstId));

        mockMvc.perform(get(API_PATH + "/assistant/sessions?page=-1&size=20").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions?page=0&size=0").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
    }

    @Test
    void userMessageAppendIsIdempotentAndRejectsConflictingReplay() throws Exception {
        TestActor owner = createActor("assistant-idempotent-owner", "assistant:read", "assistant:write");
        long sessionId = createSession(owner.caller(), "Idempotent session");
        String clientRequestId = "msg-" + UUID.randomUUID();
        String body = messageBody("Hello assistant", clientRequestId);

        MvcResult first = mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.sessionId").value((int) sessionId))
                .andExpect(jsonPath("$.ownerUserId").value((int) owner.userId()))
                .andExpect(jsonPath("$.seq").value(1))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.content").value("Hello assistant"))
                .andExpect(jsonPath("$.clientRequestId").value(clientRequestId))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn();
        long messageId = readLong(first.getResponse().getContentAsString(), "$.id");
        assertThat(first.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/assistant/sessions/" + sessionId + "/messages/" + messageId);

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) messageId))
                .andExpect(jsonPath("$.seq").value(1));

        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from rh_assistant_message where session_id = ?", Integer.class, sessionId);
        assertThat(stored).isEqualTo(1);

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageBody("Different content", clientRequestId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_MESSAGE_IDEMPOTENCY_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        long otherSessionId = createSession(owner.caller(), "Another session");
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", otherSessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_MESSAGE_IDEMPOTENCY_CONFLICT"));
        Integer otherStored = jdbcTemplate.queryForObject(
                "select count(*) from rh_assistant_message where session_id = ?", Integer.class, otherSessionId);
        assertThat(otherStored).isZero();

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageBody("   ", "blank-content-" + UUID.randomUUID())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("content"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageBody("Hello", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("clientRequestId"));
    }

    @Test
    void messageFeedUsesAfterSeqCursor() throws Exception {
        TestActor owner = createActor("assistant-feed-owner", "assistant:read", "assistant:write");
        long sessionId = createSession(owner.caller(), "Feed session");
        appendMessage(owner.caller(), sessionId, "First", "cursor-first-" + UUID.randomUUID());
        appendMessage(owner.caller(), sessionId, "Second", "cursor-second-" + UUID.randomUUID());
        appendMessage(owner.caller(), sessionId, "Third", "cursor-third-" + UUID.randomUUID());

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages?afterSeq=0&limit=2", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].seq").value(1))
                .andExpect(jsonPath("$.items[0].content").value("First"))
                .andExpect(jsonPath("$.items[1].seq").value(2))
                .andExpect(jsonPath("$.items[1].content").value("Second"))
                .andExpect(jsonPath("$.lastSeq").value(2))
                .andExpect(jsonPath("$.hasMore").value(true));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages?afterSeq=2&limit=2", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].seq").value(3))
                .andExpect(jsonPath("$.items[0].content").value("Third"))
                .andExpect(jsonPath("$.lastSeq").value(3))
                .andExpect(jsonPath("$.hasMore").value(false));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages?afterSeq=3&limit=2", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.lastSeq").value(3))
                .andExpect(jsonPath("$.hasMore").value(false));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.lastSeq").value(3));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages?afterSeq=-1", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_AFTER_SEQ"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages?limit=0", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LIMIT"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages?limit=201", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LIMIT"));
    }

    @Test
    void nonOwnerIsForbiddenWhileManagerCanReadAndAppend() throws Exception {
        TestActor owner = createActor("assistant-owner", "assistant:read", "assistant:write");
        TestActor other = createActor("assistant-other", "assistant:read", "assistant:write");
        TestActor mgt = createMgt("assistant:read", "assistant:write");
        long sessionId = createSession(owner.caller(), "Private session");
        appendMessage(owner.caller(), sessionId, "Hello from the owner", "owner-msg-" + UUID.randomUUID());
        String forbiddenBody = messageBody("Intruder message", "intruder-" + UUID.randomUUID());

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}", sessionId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(other.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(forbiddenBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_ACCESS_DENIED"));

        mockMvc.perform(get(API_PATH + "/assistant/sessions?page=0&size=20").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}", sessionId).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Private session"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId).with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].content").value("Hello from the owner"));

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(mgt.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageBody("Manager message", "mgt-msg-" + UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seq").value(2))
                .andExpect(jsonPath("$.ownerUserId").value((int) owner.userId()))
                .andExpect(jsonPath("$.role").value("USER"));
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages?afterSeq=1", sessionId)
                        .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].seq").value(2))
                .andExpect(jsonPath("$.items[0].content").value("Manager message"));
    }

    @Test
    void missingSessionReturnsNotFound() throws Exception {
        TestActor actor = createActor("assistant-missing-session", "assistant:read", "assistant:write");
        long missingId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_session", Long.class) + 100000L;

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}", missingId).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/messages", missingId).with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", missingId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageBody("Hello", "missing-" + UUID.randomUUID())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SESSION_NOT_FOUND"));
    }

    @Test
    void concurrentAppendsAllocateUniqueSequenceNumbers() throws Exception {
        TestActor owner = createActor("assistant-concurrent-owner", "assistant:read", "assistant:write");
        long sessionId = createSession(owner.caller(), "Concurrent session");
        LocalPrincipal principal = new LocalPrincipal(
                owner.userId(),
                TestAuth.ISSUER,
                owner.subject(),
                owner.subject(),
                null,
                Set.of("USER"),
                Set.of("assistant:read", "assistant:write"));
        int messageCount = 4;
        ExecutorService executor = Executors.newFixedThreadPool(messageCount);
        CountDownLatch ready = new CountDownLatch(messageCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<AssistantMessageView>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < messageCount; index++) {
                int messageIndex = index;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return assistantService.appendUserMessage(
                            sessionId,
                            "Concurrent message " + messageIndex,
                            "concurrent-" + UUID.randomUUID(),
                            principal);
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            List<Long> sequences = new ArrayList<>();
            for (Future<AssistantMessageView> future : futures) {
                sequences.add(future.get(10, TimeUnit.SECONDS).seq());
            }
            assertThat(sequences).containsExactlyInAnyOrder(1L, 2L, 3L, 4L);
        } finally {
            executor.shutdownNow();
        }
        Integer stored = jdbcTemplate.queryForObject(
                "select count(*) from rh_assistant_message where session_id = ?", Integer.class, sessionId);
        assertThat(stored).isEqualTo(messageCount);
    }

    private List<Long> permissionIdsForRole(long roleId) {
        return jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission"
                        + " where role_id = ? and permission_id in (9, 10) order by permission_id",
                Long.class,
                roleId);
    }

    private MvcResult appendMessage(
            RequestPostProcessor caller, long sessionId, String content, String clientRequestId) throws Exception {
        return mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/messages", sessionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(messageBody(content, clientRequestId)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        return createActorForSubject(prefix + "-" + UUID.randomUUID(), permissions);
    }

    private TestActor createMgt(String... permissions) throws Exception {
        return createActorForSubject("mgt-subject", permissions);
    }

    private TestActor createActorForSubject(String subject, String... permissions) throws Exception {
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId.longValue(), caller);
    }

    private long createSession(RequestPostProcessor caller, String title) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(result.getResponse().getContentAsString(), "$.id");
    }

    private static String messageBody(String content, String clientRequestId) {
        return "{\"content\":\"" + content + "\",\"clientRequestId\":\"" + clientRequestId + "\"}";
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }
}

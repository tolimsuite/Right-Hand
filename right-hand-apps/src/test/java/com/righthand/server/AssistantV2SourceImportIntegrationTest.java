package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssistantV2SourceImportIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void sourceImportUploadAdvanceAndCancelLifecycle() throws Exception {
        TestActor actor = createActor("v2-source-import", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Source import session");
        String clientRequestId = "import-" + UUID.randomUUID();
        String content = "x".repeat(1500);
        String uploadBody = "{\"clientRequestId\":\"" + clientRequestId
                + "\",\"filename\":\"notes.txt\",\"contentType\":\"text/plain\","
                + "\"title\":\"Notes\",\"content\":\"" + content + "\"}";

        MvcResult uploaded = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/source-imports", sessionId)
                                .with(actor.caller())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(uploadBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.totalParts").value(2))
                .andExpect(jsonPath("$.processedParts").value(0))
                .andExpect(jsonPath("$.totalBytes").value(1500))
                .andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.parts.length()").value(2))
                .andExpect(jsonPath("$.parts[0].partIndex").value(0))
                .andReturn();
        long importId = longAt(uploaded.getResponse().getContentAsString(), "$.id");
        List<String> parts = JsonPath.read(uploaded.getResponse().getContentAsString(), "$.parts[*].content");
        assertThat(parts).hasSize(2);
        assertThat(parts.get(0)).hasSize(1000);
        assertThat(parts.get(1)).hasSize(500);

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/source-imports", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(uploadBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) importId));
        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/source-imports", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientRequestId\":\"" + clientRequestId
                                + "\",\"filename\":\"other.txt\",\"content\":\"different\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SOURCE_IMPORT_IDEMPOTENCY_CONFLICT"));

        mockMvc.perform(get(API_PATH + "/assistant/sessions/{sessionId}/source-imports", sessionId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get(API_PATH + "/assistant/source-imports/{importId}", importId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filename").value("notes.txt"))
                .andExpect(jsonPath("$.parts.length()").value(2));
        mockMvc.perform(get(API_PATH + "/assistant/source-imports/{importId}/command", importId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nextAction").value("ADVANCE"))
                .andExpect(jsonPath("$.allowedCommands.length()").value(2))
                .andExpect(jsonPath("$.revision").value(0));
        mockMvc.perform(get(API_PATH + "/assistant/source-imports/{importId}/content?page=0&size=1", importId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].partIndex").value(0))
                .andExpect(jsonPath("$.items[0].status").value("PENDING"));

        mockMvc.perform(post(API_PATH + "/assistant/source-imports/{importId}/advance", importId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedRevision\":0,\"maxParts\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processedParts").value(1))
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.revision").value(1));
        mockMvc.perform(post(API_PATH + "/assistant/source-imports/{importId}/advance", importId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedRevision\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processedParts").value(2))
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
        mockMvc.perform(post(API_PATH + "/assistant/source-imports/{importId}/advance", importId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SOURCE_IMPORT_NOT_PROCESSING"));
        mockMvc.perform(get(API_PATH + "/assistant/source-imports/{importId}/command", importId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nextAction").value("NONE"))
                .andExpect(jsonPath("$.allowedCommands.length()").value(0));
        mockMvc.perform(post(API_PATH + "/assistant/source-imports/{importId}/cancel", importId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SOURCE_IMPORT_NOT_CANCELLABLE"));

        long cancellableId = uploadImport(actor.caller(), sessionId, "cancel-a");
        mockMvc.perform(post(API_PATH + "/assistant/source-imports/{importId}/cancel", cancellableId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedRevision\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        mockMvc.perform(post(API_PATH + "/assistant/source-imports/{importId}/cancel", cancellableId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        long conflictId = uploadImport(actor.caller(), sessionId, "conflict-a");
        mockMvc.perform(post(API_PATH + "/assistant/source-imports/{importId}/advance", conflictId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedRevision\":99}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SOURCE_IMPORT_REVISION_CONFLICT"));

        mockMvc.perform(post(API_PATH + "/assistant/sessions/{sessionId}/source-imports", sessionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientRequestId\":\"" + UUID.randomUUID()
                                + "\",\"filename\":\"empty.txt\",\"content\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        TestActor intruder = createActor("v2-source-import-intruder", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/source-imports/{importId}", importId)
                        .with(intruder.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/assistant/source-imports/999999999").with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_SOURCE_IMPORT_NOT_FOUND"));
    }

    @Test
    void commandRecoveryPageLookupAndIdempotency() throws Exception {
        TestActor actor = createActor("v2-command", "assistant:read", "assistant:write");
        long sessionId = createSession(actor.caller(), "Command session");
        String clientRequestId = "cmd-" + UUID.randomUUID();
        String body = "{\"sessionId\":" + sessionId + ",\"clientRequestId\":\"" + clientRequestId
                + "\",\"kind\":\"MESSAGE_SEND\",\"payload\":{\"content\":\"hello\"}}";

        MvcResult created = mockMvc.perform(post(API_PATH + "/assistant/commands")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECORDED"))
                .andExpect(jsonPath("$.kind").value("MESSAGE_SEND"))
                .andExpect(jsonPath("$.payload.content").value("hello"))
                .andReturn();
        long commandId = longAt(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post(API_PATH + "/assistant/commands")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) commandId));
        mockMvc.perform(post(API_PATH + "/assistant/commands")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":" + sessionId + ",\"clientRequestId\":\""
                                + clientRequestId + "\",\"kind\":\"OTHER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSISTANT_COMMAND_IDEMPOTENCY_CONFLICT"));

        mockMvc.perform(get(API_PATH + "/assistant/commands?sessionId=" + sessionId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) commandId));
        mockMvc.perform(get(API_PATH + "/assistant/commands?sessionId=" + sessionId + "&status=APPLIED")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get(API_PATH + "/assistant/commands/lookup?sessionId=" + sessionId
                        + "&clientRequestId=" + clientRequestId)
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) commandId));
        mockMvc.perform(get(API_PATH + "/assistant/commands/{commandId}", commandId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientRequestId").value(clientRequestId));
        mockMvc.perform(get(API_PATH + "/assistant/commands/lookup?sessionId=" + sessionId
                        + "&clientRequestId=missing-" + UUID.randomUUID())
                        .with(actor.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_COMMAND_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assistant/commands?page=-1").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));

        TestActor intruder = createActor("v2-command-intruder", "assistant:read");
        mockMvc.perform(get(API_PATH + "/assistant/commands/{commandId}", commandId)
                        .with(intruder.caller()))
                .andExpect(status().isForbidden());
    }

    @Test
    void skillDirectoryPageIsAvailableToAssistantReaders() throws Exception {
        TestActor actor = createActor("v2-skill-dir", "assistant:read", "skill:manage");
        String skillCode = "v2-dir-" + UUID.randomUUID().toString().substring(0, 8);
        mockMvc.perform(post(API_PATH + "/skills")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + skillCode + "\",\"name\":\"Directory skill\"}"))
                .andExpect(status().isCreated());

        MvcResult page = mockMvc.perform(get(API_PATH + "/assistant/skills?page=0&size=20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andReturn();
        List<String> codes = JsonPath.read(page.getResponse().getContentAsString(), "$.items[*].code");
        assertThat(codes).contains(skillCode);

        TestActor unprivileged = createActor("v2-skill-dir-no-perm");
        mockMvc.perform(get(API_PATH + "/assistant/skills").with(unprivileged.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/assistant/skills?page=-1").with(actor.caller()))
                .andExpect(status().isBadRequest());
    }

    private long uploadImport(RequestPostProcessor caller, long sessionId, String prefix) throws Exception {
        MvcResult result = mockMvc.perform(
                        post(API_PATH + "/assistant/sessions/{sessionId}/source-imports", sessionId)
                                .with(caller)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"clientRequestId\":\"" + prefix + "-" + UUID.randomUUID()
                                        + "\",\"filename\":\"a.txt\",\"content\":\"short content\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return longAt(result.getResponse().getContentAsString(), "$.id");
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        RequestPostProcessor caller = auth(prefix + "-" + UUID.randomUUID(), permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(userId.longValue(), caller);
    }

    private long createSession(RequestPostProcessor caller, String title) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/assistant/sessions")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return longAt(result.getResponse().getContentAsString(), "$.id");
    }

    private static long longAt(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(long userId, RequestPostProcessor caller) {
    }
}

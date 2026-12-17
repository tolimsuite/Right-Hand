package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
class CanvasFlowIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void projectWorkspaceAndCanvasOperationsPersistWithIdempotency() throws Exception {
        String subject = "canvas-user-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(
                subject, "project:read", "project:write", "canvas:read", "canvas:write");

        mockMvc.perform(post(API_PATH + "/projects")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));

        MvcResult createProject = mockMvc.perform(post(API_PATH + "/projects")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"First canvas\",\"description\":\"Migration slice\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.name").value("First canvas"))
                .andReturn();
        long projectId = readLong(createProject.getResponse().getContentAsString(), "$.id");
        long workspaceId = readLong(createProject.getResponse().getContentAsString(), "$.workspaceId");

        mockMvc.perform(get(API_PATH + "/projects?page=0&size=10").with(caller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) projectId));

        mockMvc.perform(get(API_PATH + "/workspaces/" + workspaceId).with(caller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.eventSeq").value(0))
                .andExpect(jsonPath("$.objects.length()").value(0));

        String firstOperation = "op-" + UUID.randomUUID();
        String firstBody = "{\"operationId\":\"" + firstOperation + "\",\"mutations\":["
                + "{\"action\":\"UPSERT\",\"objectId\":\"text-1\",\"objectType\":\"TEXT\","
                + "\"content\":{\"title\":\"Prompt\",\"text\":\"A cat\",\"x\":10,\"y\":20}}]}";
        mockMvc.perform(post(API_PATH + "/workspaces/" + workspaceId + "/operations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.eventSeq").value(1))
                .andExpect(jsonPath("$.objects[0].objectId").value("text-1"))
                .andExpect(jsonPath("$.objects[0].version").value(1));

        mockMvc.perform(post(API_PATH + "/workspaces/" + workspaceId + "/operations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.eventSeq").value(1));

        mockMvc.perform(get(API_PATH + "/workspaces/" + workspaceId + "/changes?afterSeq=0&limit=10").with(caller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.lastEventSeq").value(1))
                .andExpect(jsonPath("$.hasMore").value(false));

        String secondOperation = "op-" + UUID.randomUUID();
        String secondBody = "{\"operationId\":\"" + secondOperation + "\",\"mutations\":["
                + "{\"action\":\"UPSERT\",\"objectId\":\"text-1\",\"objectType\":\"TEXT\","
                + "\"content\":{\"title\":\"Prompt v2\",\"text\":\"A dog\",\"x\":12,\"y\":24}},"
                + "{\"action\":\"UPSERT\",\"objectId\":\"image-1\",\"objectType\":\"IMAGE\","
                + "\"content\":{\"title\":\"Output\",\"x\":100,\"y\":24}}]}";
        mockMvc.perform(post(API_PATH + "/workspaces/" + workspaceId + "/operations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.eventSeq").value(2))
                .andExpect(jsonPath("$.objects.length()").value(2));

        mockMvc.perform(get(API_PATH + "/workspaces/" + workspaceId).with(caller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.objects.length()").value(2))
                .andExpect(jsonPath("$.objects[0].title").value("Prompt v2"))
                .andExpect(jsonPath("$.objects[0].version").value(2));

        mockMvc.perform(post(API_PATH + "/workspaces/" + workspaceId + "/operations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operationId\":\"" + firstOperation + "\",\"mutations\":[{\"action\":\"DELETE\",\"objectId\":\"text-1\"}]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPERATION_ID_CONFLICT"));

        String otherSubject = "canvas-intruder-" + UUID.randomUUID();
        mockMvc.perform(get(API_PATH + "/workspaces/" + workspaceId)
                        .with(auth(otherSubject, "canvas:read")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }
}

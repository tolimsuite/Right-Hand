package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.util.UUID;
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
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssistantMemoryIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void memoryCrudPaginatesAndNeverExposesAnotherOwnersMemoriesEvenToMgts() throws Exception {
        TestActor owner = createActor("memory-owner", "assistant:read", "assistant:write");
        TestActor other = createActor("memory-other", "assistant:read", "assistant:write");
        TestActor mgt = createMgt("assistant:read", "assistant:write");

        MvcResult firstCreated = mockMvc.perform(post(API_PATH + "/assistant/memories").with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("content", "First memory"))))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.ownerUserId").value((int) owner.userId()))
                .andExpect(jsonPath("$.content").value("First memory"))
                .andReturn();
        String firstBody = firstCreated.getResponse().getContentAsString();
        long firstId = readLong(firstBody, "$.id");
        assertThat(URI.create(firstCreated.getResponse().getHeader("Location")).getPath())
                .isEqualTo(API_PATH + "/assistant/memories/" + firstId);
        assertThat((Object) JsonPath.read(firstBody, "$.sourceRunId")).isNull();
        assertThat(readString(firstBody, "$.createdAt")).isNotEmpty();
        assertThat(readString(firstBody, "$.updatedAt")).isNotEmpty();

        MvcResult secondCreated = mockMvc.perform(post(API_PATH + "/assistant/memories").with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("content", "Second memory"))))
                .andExpect(status().isCreated())
                .andReturn();
        long secondId = readLong(secondCreated.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get(API_PATH + "/assistant/memories").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].id").value((int) secondId))
                .andExpect(jsonPath("$.items[0].content").value("Second memory"))
                .andExpect(jsonPath("$.items[1].id").value((int) firstId));
        mockMvc.perform(get(API_PATH + "/assistant/memories?page=1&size=1").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) firstId));
        mockMvc.perform(get(API_PATH + "/assistant/memories?page=2&size=1").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get(API_PATH + "/assistant/memories").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get(API_PATH + "/assistant/memories").with(mgt.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", firstId).with(other.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_MEMORY_NOT_FOUND"));
        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", firstId).with(mgt.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_MEMORY_NOT_FOUND"));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_assistant_memory where owner_user_id = ?",
                Integer.class, owner.userId())).isEqualTo(2);

        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", secondId).with(owner.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", secondId).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_MEMORY_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assistant/memories").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) firstId));
        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", firstId).with(owner.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/assistant/memories").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void memoryPermissionsAndValidationAreEnforced() throws Exception {
        TestActor owner = createActor("memory-access-owner", "assistant:read", "assistant:write");
        TestActor reader = createActor("memory-access-reader", "assistant:read");
        TestActor writer = createActor("memory-access-writer", "assistant:write");
        TestActor mgt = createMgt("assistant:read", "assistant:write");
        String body = objectMapper.writeValueAsString(java.util.Map.of("content", "Owner secret"));

        mockMvc.perform(post(API_PATH + "/assistant/memories")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/assistant/memories"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", 1L))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(API_PATH + "/assistant/memories").with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/assistant/memories").with(writer.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MvcResult created = mockMvc.perform(post(API_PATH + "/assistant/memories").with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn();
        long memoryId = readLong(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", memoryId).with(reader.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", memoryId).with(writer.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_MEMORY_NOT_FOUND"));
        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", memoryId).with(mgt.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_MEMORY_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/assistant/memories").with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(post(API_PATH + "/assistant/memories").with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("content"));
        mockMvc.perform(post(API_PATH + "/assistant/memories").with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("content", "a".repeat(2001)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("content"));
        mockMvc.perform(get(API_PATH + "/assistant/memories?page=-1&size=20").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/assistant/memories?page=0&size=0").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/assistant/memories?page=0&size=101").with(owner.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        long missingMemoryId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_assistant_memory", Long.class) + 100000L;
        mockMvc.perform(delete(API_PATH + "/assistant/memories/{memoryId}", missingMemoryId).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ASSISTANT_MEMORY_NOT_FOUND"));
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId, caller);
    }

    private TestActor createMgt(String... permissions) throws Exception {
        RequestPostProcessor caller = auth("mgt-subject", permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor("mgt-subject", userId, caller);
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static String readString(String body, String path) {
        return JsonPath.read(body, path).toString();
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }
}

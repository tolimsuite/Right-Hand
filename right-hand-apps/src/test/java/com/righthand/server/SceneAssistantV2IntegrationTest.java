package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
class SceneAssistantV2IntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void sceneAssistantAvailabilityFollowsGlobalUserAndNodeState() throws Exception {
        TestActor manager = createActor("scene-assistant-manager", "compute:read", "compute:manage");
        TestActor reader = createActor("scene-assistant-reader", "compute:read");
        String shortId = UUID.randomUUID().toString().substring(0, 8);
        String pool = "pool-scene-" + shortId;

        setGlobalDisabled(manager);
        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"poolCode\":\"" + pool + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_SCENE_ASSISTANT_UNAVAILABLE"));
        String disabledAvailability = mockMvc.perform(get(API_PATH + "/compute/scene-assistant/availability")
                        .with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.globalEnabled").value(false))
                .andExpect(jsonPath("$.reason").value("SCENE_ASSISTANT_DISABLED"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat((String) JsonPath.read(disabledAvailability, "$.poolCode")).isNull();

        long nodeId = createNode(manager, pool, "scene_assistant");
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/probe", nodeId)
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(probeJson("scene_assistant")))
                .andExpect(status().isOk());
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/activate", nodeId).with(manager.caller()))
                .andExpect(status().isOk());
        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"poolCode\":\"" + pool + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPUTE_SCENE_ASSISTANT_UNAVAILABLE"));
        recordHealth(manager, nodeId, "ONLINE");

        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"poolCode\":\"" + pool + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.poolCode").value(pool))
                .andExpect(jsonPath("$.eligibleNodeCount").value(1));
        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/settings").with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.poolCode").value(pool));
        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/availability").with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.globalEnabled").value(true))
                .andExpect(jsonPath("$.userEnabled").value(true))
                .andExpect(jsonPath("$.eligibleNodeCount").value(1));

        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings/me")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/availability").with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.userEnabled").value(false))
                .andExpect(jsonPath("$.reason").value("SCENE_ASSISTANT_USER_DISABLED"));
        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings/me")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/availability").with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));

        recordHealth(manager, nodeId, "UNAVAILABLE");
        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/availability").with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.eligibleNodeCount").value(0))
                .andExpect(jsonPath("$.reason").value("SCENE_ASSISTANT_NO_ELIGIBLE_NODE"));
        setGlobalDisabled(manager);
        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/availability").with(reader.caller()))
                .andExpect(jsonPath("$.reason").value("SCENE_ASSISTANT_DISABLED"));
    }

    @Test
    void sceneAssistantSettingsEnforcePermissionsAndValidation() throws Exception {
        TestActor manager = createActor("scene-assistant-settings-manager", "compute:read", "compute:manage");
        TestActor reader = createActor("scene-assistant-settings-reader", "compute:read");
        TestActor nobody = createActor("scene-assistant-settings-nobody");

        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/settings")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/settings").with(nobody.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings")
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false,\"poolCode\":\"bad pool\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_COMPUTE_TOKEN"));

        MvcResult defaultSetting = mockMvc.perform(get(API_PATH + "/compute/scene-assistant/settings/me")
                        .with(reader.caller()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat((Boolean) JsonPath.read(defaultSetting.getResponse().getContentAsString(), "$.enabled"))
                .isTrue();
        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings/me")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/settings/me").with(nobody.caller()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings/me")
                        .with(reader.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        TestActor otherReader = createActor("scene-assistant-settings-other", "compute:read");
        mockMvc.perform(get(API_PATH + "/compute/scene-assistant/settings/me").with(otherReader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
    }

    private void setGlobalDisabled(TestActor actor) throws Exception {
        mockMvc.perform(put(API_PATH + "/compute/scene-assistant/settings")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk());
    }

    private void recordHealth(TestActor actor, long nodeId, String status) throws Exception {
        mockMvc.perform(post(API_PATH + "/compute/nodes/{nodeId}/health", nodeId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + status + "\"}"))
                .andExpect(status().isOk());
    }

    private long createNode(TestActor actor, String pool, String taskKind) throws Exception {
        MvcResult created = mockMvc.perform(post(API_PATH + "/compute/nodes")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"scene assistant node " + pool + "\","
                                + "\"endpoint\":\"https://compute.example.test\",\"poolCode\":\"" + pool + "\","
                                + "\"engines\":[\"threejs\"],\"taskKinds\":[\"" + taskKind + "\"],"
                                + "\"maxConcurrency\":1,\"cpuMillis\":8000,\"memoryBytes\":16000,\"scratchBytes\":32000}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.<Number>read(created.getResponse().getContentAsString(), "$.id").longValue();
    }

    private static String probeJson(String taskKind) {
        return "{\"workerId\":\"worker-scene-1\",\"securityMode\":\"LOCAL_ACCEPTANCE\","
                + "\"engines\":[\"threejs\"],\"taskKinds\":[\"" + taskKind + "\"],"
                + "\"cpuMillis\":8000,\"memoryBytes\":16000,\"scratchBytes\":32000,"
                + "\"maxConcurrency\":1,\"activeJobs\":0}";
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        Number userId = JsonPath.read(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId.longValue(), caller);
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }
}

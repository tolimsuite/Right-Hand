package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RuntimeAgentLifecycleIntegrationTest {
    private static final String ADMIN = "admin-subject";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private ModelProviderRepository providerRepository;
    @Autowired
    private AiModelRepository modelRepository;

    @Test
    void agentDraftPublishActivateFlowPersistsBindings() throws Exception {
        String modelCode = createModel();
        PublishedSkill skill = publishTestSkill(modelCode);
        long agentId = createAgent(admin(), "agent_" + uniqueSuffix());

        mockMvc.perform(get("/api/v1/runtime-agents/{agentId}", agentId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersionId").doesNotExist());
        mockMvc.perform(get("/api/v1/runtime-agents/{agentId}/draft", agentId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persisted").value(false));
        mockMvc.perform(get("/api/v1/runtime-agent-options/models").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.modelCode == '" + modelCode + "')]").exists());
        mockMvc.perform(get("/api/v1/runtime-agent-options/tools").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.toolCode == 'skill.invoke')]").exists());
        mockMvc.perform(get("/api/v1/runtime-agent-options/skills").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.skillId == " + skill.skillId() + ")]").exists());

        Map<String, Object> payload = agentPayload(modelCode);
        payload.put("skillBindings", List.of(Map.of(
                "skillId", skill.skillId(), "skillVersionId", skill.versionId())));
        payload.put("toolBindings", List.of(Map.of(
                "toolCode", "skill.invoke",
                "contractVersion", "1.0.0",
                "schemaDigest", "abc123")));
        payload.put("resources", List.of(Map.of(
                "path", "references/notes.md",
                "contentType", "text/markdown",
                "content", "Runtime agent notes")));

        MvcResult saved = mockMvc.perform(put("/api/v1/runtime-agents/{agentId}/draft", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persisted").value(true))
                .andReturn();
        String digest = readString(saved, "$.digest");
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/draft/validate", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/draft/publish", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("version", "1.0.0", "expectedDigest", "a".repeat(64)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUNTIME_AGENT_DRAFT_DIGEST_CONFLICT"));
        MvcResult published = mockMvc.perform(
                        post("/api/v1/runtime-agents/{agentId}/draft/publish", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("version", "1.0.0", "expectedDigest", digest))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("1.0.0"))
                .andExpect(jsonPath("$.current").value(false))
                .andExpect(jsonPath("$.skillBindings.length()").value(1))
                .andExpect(jsonPath("$.skillBindings[0].skillCode").value(skill.code()))
                .andExpect(jsonPath("$.toolBindings.length()").value(1))
                .andReturn();
        long versionId = readLong(published, "$.id");
        mockMvc.perform(get("/api/v1/runtime-agents/{agentId}/versions", agentId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(get("/api/v1/runtime-agent-versions/{versionId}", versionId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) versionId));
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/versions/{versionId}/activate",
                        agentId, versionId).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current").value(true));
        mockMvc.perform(get("/api/v1/runtime-agents/{agentId}", agentId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersionId").value((int) versionId));

        mockMvc.perform(put("/api/v1/runtime-agents/{agentId}/draft", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(payload)))
                .andExpect(status().isOk());
        MvcResult again = mockMvc.perform(get("/api/v1/runtime-agents/{agentId}/draft", agentId)
                        .with(admin()))
                .andExpect(status().isOk())
                .andReturn();
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/draft/publish", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(again, "$.digest")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUNTIME_AGENT_VERSION_CONFLICT"));
        mockMvc.perform(delete("/api/v1/runtime-agents/{agentId}/draft", agentId).with(admin()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/runtime-agents/{agentId}/draft", agentId).with(admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RUNTIME_AGENT_DRAFT_NOT_FOUND"));
    }

    @Test
    void agentValidationIdentityStatusDeleteRestoreAndModuleBindings() throws Exception {
        String modelCode = createModel();
        long agentId = createAgent(admin(), "agent_status_" + uniqueSuffix());
        Map<String, Object> invalid = new LinkedHashMap<>();
        invalid.put("systemPrompt", "");
        invalid.put("defaultModelCode", "missing-" + uniqueSuffix());
        invalid.put("selectableModelCodes", List.of());
        invalid.put("inputSchemaJson", "not-json");
        invalid.put("outputSchemaJson", "{}");
        invalid.put("skillBindings", List.of(Map.of("skillId", 999999L, "skillVersionId", 999999L)));
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/draft/validate", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invalid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));
        MvcResult invalidSaved = mockMvc.perform(put("/api/v1/runtime-agents/{agentId}/draft", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invalid)))
                .andExpect(status().isOk())
                .andReturn();
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/draft/publish", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(invalidSaved, "$.digest")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RUNTIME_AGENT_DRAFT_INVALID"));

        mockMvc.perform(patch("/api/v1/runtime-agents/{agentId}/identity", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Renamed Agent", "visibility", "PUBLIC"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed Agent"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC"));
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/status", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/status", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "ACTIVE"))))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/runtime-agents/{agentId}", agentId).with(admin()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/runtime-agents/{agentId}", agentId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedAt").isNotEmpty());
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/restore", agentId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedAt").doesNotExist())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        mockMvc.perform(get("/api/v1/runtime-agents/{agentId}/draft", agentId).with(admin()))
                .andExpect(status().isOk());

        long activeAgent = createAgent(admin(), "agent_bind_" + uniqueSuffix());
        long versionId = publishAgentVersion(activeAgent, modelCode);
        MvcResult modules = mockMvc.perform(get("/api/v1/runtime-module-bindings").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andReturn();
        List<String> codes = JsonPath.read(
                modules.getResponse().getContentAsString(), "$[*].moduleCode");
        assertThat(codes).contains("UNIVERSAL", "SCREENWRITER", "SPATIAL_PREVIS");
        List<Integer> universalRevision = JsonPath.read(
                modules.getResponse().getContentAsString(),
                "$[?(@.moduleCode == 'UNIVERSAL')].revision");
        int revision = universalRevision.getFirst();
        mockMvc.perform(post("/api/v1/runtime-module-bindings/UNIVERSAL/activate")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "agentId", activeAgent,
                                "versionId", versionId,
                                "expectedRevision", revision))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moduleCode").value("UNIVERSAL"))
                .andExpect(jsonPath("$.agentId").value((int) activeAgent))
                .andExpect(jsonPath("$.agentCode").isString());
        mockMvc.perform(post("/api/v1/runtime-module-bindings/UNIVERSAL/activate")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "agentId", activeAgent,
                                "versionId", versionId,
                                "expectedRevision", revision))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUNTIME_MODULE_BINDING_CONFLICT"));
        mockMvc.perform(post("/api/v1/runtime-module-bindings/MISSING/activate")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "agentId", activeAgent, "versionId", versionId, "expectedRevision", 0))))
                .andExpect(status().isNotFound());
    }

    @Test
    void builtinSkillDependenciesPrepareAndGovernanceImpactAndRetire() throws Exception {
        JwtRequestPostProcessor reader = auth("runtime-governance-reader-" + uniqueSuffix(), "runtime:read");
        mockMvc.perform(get("/api/v1/runtime-agents/builtin-skill-dependencies").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3));
        mockMvc.perform(post("/api/v1/runtime-agents/builtin-skill-dependencies/prepare").with(reader))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/runtime-agents/builtin-skill-dependencies/prepare").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value(org.hamcrest.Matchers.not("MISSING")))
                .andExpect(jsonPath("$.items[0].skillId").isNumber());
        mockMvc.perform(post("/api/v1/runtime-agents/builtin-skill-dependencies/prepare").with(admin()))
                .andExpect(status().isOk());

        String modelCode = createModel();
        long agentId = createAgent(admin(), "agent_gov_" + uniqueSuffix());
        long versionId = publishAgentVersion(agentId, modelCode);
        MvcResult modules = mockMvc.perform(get("/api/v1/runtime-module-bindings").with(admin()))
                .andReturn();
        List<Integer> universalRevision = JsonPath.read(
                modules.getResponse().getContentAsString(),
                "$[?(@.moduleCode == 'UNIVERSAL')].revision");
        mockMvc.perform(post("/api/v1/runtime-module-bindings/UNIVERSAL/activate")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "agentId", agentId,
                                "versionId", versionId,
                                "expectedRevision", universalRevision.getFirst()))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/runtime-models/{modelCode}/impact", modelCode).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetType").value("MODEL"))
                .andExpect(jsonPath("$.retired").value(false))
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.references[?(@.resourceType == 'AGENT')]").exists());
        mockMvc.perform(post("/api/v1/runtime-models/{modelCode}/retire", modelCode)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Superseded by a newer model"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retired").value(true));
        mockMvc.perform(post("/api/v1/runtime-models/{modelCode}/retire", modelCode)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Again"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUNTIME_MODEL_ALREADY_RETIRED"));
        mockMvc.perform(get("/api/v1/runtime-agent-options/models").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.modelCode == '" + modelCode + "')]").doesNotExist());

        mockMvc.perform(get("/api/v1/runtime-agents/{agentId}/impact", agentId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetType").value("AGENT"))
                .andExpect(jsonPath("$.references[?(@.resourceType == 'MODULE_BINDING')]").exists())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/retire", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Agent retired"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retired").value(true));
        mockMvc.perform(get("/api/v1/runtime-agents/{agentId}", agentId).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        MvcResult bindingsAfterRetire = mockMvc.perform(
                        get("/api/v1/runtime-module-bindings").with(admin()))
                .andExpect(status().isOk())
                .andReturn();
        List<Object> boundAgentIds = JsonPath.read(
                bindingsAfterRetire.getResponse().getContentAsString(),
                "$[?(@.moduleCode == 'UNIVERSAL')].agentId");
        assertThat(boundAgentIds).hasSize(1);
        assertThat(boundAgentIds.getFirst()).isNull();
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/retire", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Again"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RUNTIME_AGENT_ALREADY_RETIRED"));
    }

    @Test
    void agentPermissionsAndCreatorOwnershipAreEnforced() throws Exception {
        mockMvc.perform(get("/api/v1/runtime-agents"))
                .andExpect(status().isUnauthorized());
        JwtRequestPostProcessor reader = auth("agent-reader-" + uniqueSuffix(), "runtime:read");
        mockMvc.perform(get("/api/v1/runtime-agents").with(reader))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/runtime-agents")
                        .with(reader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("agentCode", "denied_" + uniqueSuffix(), "name", "Denied"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post("/api/v1/runtime-agents/builtin-skill-dependencies/prepare").with(reader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/runtime/catalog/groups"))
                .andExpect(status().isUnauthorized());

        String adminAgentCode = "admin_agent_" + uniqueSuffix();
        long adminAgentId = createAgent(admin(), adminAgentCode);
        JwtRequestPostProcessor creator = auth(
                "agent-creator-" + uniqueSuffix(), "runtime:read", "runtime:execute");
        String code = "creator_agent_" + uniqueSuffix();
        MvcResult created = mockMvc.perform(post("/api/v1/runtime/creator/agents")
                        .with(creator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("agentCode", code, "name", "Creator Agent"))))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
        long creatorAgentId = readLong(created, "$.id");
        mockMvc.perform(get("/api/v1/runtime/creator/agents").with(creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.agentCode == '" + code + "')]").exists());
        String modelCode = createModel();
        MvcResult draft = mockMvc.perform(put(
                        "/api/v1/runtime/creator/agents/{agentId}/draft", creatorAgentId)
                        .with(creator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(agentPayload(modelCode))))
                .andExpect(status().isOk())
                .andReturn();
        mockMvc.perform(post(
                        "/api/v1/runtime/creator/agents/{agentId}/draft/publish", creatorAgentId)
                        .with(creator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(draft, "$.digest")))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/runtime/creator/agents/{agentId}/status", creatorAgentId)
                        .with(creator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        mockMvc.perform(get("/api/v1/runtime/creator/agents/{agentId}/draft", adminAgentId)
                        .with(creator))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RUNTIME_AGENT_ACCESS_DENIED"));
        mockMvc.perform(get("/api/v1/runtime/creator/agents"))
                .andExpect(status().isUnauthorized());
    }

    private long createAgent(JwtRequestPostProcessor caller, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/runtime-agents")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "agentCode", code,
                                "name", "Agent " + code,
                                "description", "Runtime agent test",
                                "visibility", "PRIVATE"))))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
        return readLong(result, "$.id");
    }

    private long publishAgentVersion(long agentId, String modelCode) throws Exception {
        MvcResult saved = mockMvc.perform(put("/api/v1/runtime-agents/{agentId}/draft", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(agentPayload(modelCode))))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult published = mockMvc.perform(
                        post("/api/v1/runtime-agents/{agentId}/draft/publish", agentId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(saved, "$.digest")))))
                .andExpect(status().isOk())
                .andReturn();
        long versionId = readLong(published, "$.id");
        mockMvc.perform(post("/api/v1/runtime-agents/{agentId}/versions/{versionId}/activate",
                        agentId, versionId).with(admin()))
                .andExpect(status().isOk());
        return versionId;
    }

    private Map<String, Object> agentPayload(String modelCode) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("mainMarkdown", "Runtime agent instructions");
        payload.put("systemPrompt", "You are a runtime test agent.");
        payload.put("executorType", "ASSISTANT_LOOP");
        payload.put("protocolVersion", "assistant-loop/v1");
        payload.put("modelCapabilityCode", "text.chat");
        payload.put("defaultModelCode", modelCode);
        payload.put("selectableModelCodes", List.of(modelCode));
        payload.put("temperatureBasisPoints", 70);
        payload.put("maxTurns", 12);
        payload.put("maxToolCalls", 12);
        payload.put("checkpointPolicy", "TOOL_BOUNDARY");
        payload.put("inputSchemaJson", "{\"type\":\"object\"}");
        payload.put("outputSchemaJson", "{\"type\":\"object\"}");
        payload.put("responsePolicyMode", "NATIVE_TOOL_STREAM");
        payload.put("maxRepairAttempts", 0);
        payload.put("skillBindings", List.of());
        payload.put("toolBindings", List.of());
        payload.put("resources", List.of());
        return payload;
    }

    private PublishedSkill publishTestSkill(String modelCode) throws Exception {
        String code = "runtime_agent_skill_" + uniqueSuffix();
        MvcResult created = mockMvc.perform(post("/api/v1/skill-admin/skills")
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", code,
                                "name", "Agent dependency skill",
                                "visibility", "PRIVATE",
                                "invocationScope", "ENTRYPOINT"))))
                .andExpect(status().isCreated())
                .andReturn();
        long skillId = readLong(created, "$.id");
        Map<String, Object> draft = new LinkedHashMap<>();
        draft.put("systemPrompt", "Bound skill");
        draft.put("inputSchemaJson", "{\"type\":\"object\"}");
        draft.put("outputSchemaJson", "{\"type\":\"object\"}");
        draft.put("defaultModelCode", modelCode);
        draft.put("selectableModelCodes", List.of(modelCode));
        draft.put("maxOutputTokens", 4096);
        draft.put("contextWindowTokens", 8192);
        draft.put("safetyMarginTokens", 1024);
        draft.put("resources", List.of());
        draft.put("dependencies", List.of());
        MvcResult saved = mockMvc.perform(put("/api/v1/skills/{skillId}/draft", skillId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draft)))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult published = mockMvc.perform(post("/api/v1/skills/{skillId}/draft/publish", skillId)
                        .with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(saved, "$.digest")))))
                .andExpect(status().isOk())
                .andReturn();
        long versionId = readLong(published, "$.id");
        return new PublishedSkill(skillId, versionId, code);
    }

    private String createModel() {
        String suffix = uniqueSuffix();
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix, "Agent provider", "test-agent-provider",
                "http://provider.invalid", null, true, Instant.now()));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(), "agent-model-" + suffix, "Agent test model", "TEXT",
                new BigDecimal("0.0000"), true, Instant.now()));
        return model.getModelCode();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private static JwtRequestPostProcessor admin() {
        return auth(
                ADMIN,
                "skill:read", "skill:manage", "skill:execute",
                "skill:run:read", "skill:moderate",
                "runtime:read", "runtime:manage", "runtime:execute");
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static long readLong(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }

    private static String readString(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private record PublishedSkill(long skillId, long versionId, String code) {
    }
}

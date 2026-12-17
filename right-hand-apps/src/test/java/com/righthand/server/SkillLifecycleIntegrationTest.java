package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static com.righthand.server.TestAuth.mgtAuth;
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
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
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
@Import(SkillLifecycleIntegrationTest.TestTextProviderConfiguration.class)
class SkillLifecycleIntegrationTest {
    private static final String TEST_PROTOCOL = "test-skill-lifecycle-text";
    private static final String MGT = "mgt-subject";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private ModelProviderRepository providerRepository;
    @Autowired
    private AiModelRepository modelRepository;

    @Test
    void skillDraftPublishActivateAndTryRunFlow() throws Exception {
        String modelCode = createModel();
        long skillId = createSkill(mgt(), "lifecycle_skill_" + uniqueSuffix());

        mockMvc.perform(get(API_PATH + "/skills/{skillId}/draft", skillId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persisted").value(false))
                .andExpect(jsonPath("$.draftId").doesNotExist());

        Map<String, Object> outOfRange = draftBody(modelCode, false);
        outOfRange.put("maxOutputTokens", 0);
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/validate", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(outOfRange)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        MvcResult saved = mockMvc.perform(put(API_PATH + "/skills/{skillId}/draft", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(modelCode, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persisted").value(true))
                .andExpect(jsonPath("$.digest").isString())
                .andExpect(jsonPath("$.payload.defaultModelCode").value(modelCode))
                .andReturn();
        String digest = readString(saved, "$.digest");

        mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/validate", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(modelCode, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.issues.length()").value(0));

        mockMvc.perform(put(API_PATH + "/skills/{skillId}/draft", skillId)
                        .param("expectedDigest", "a".repeat(64))
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(modelCode, true))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKILL_DRAFT_DIGEST_CONFLICT"));

        mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/publish", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("version", "1.0.0", "expectedDigest", "b".repeat(64)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKILL_DRAFT_DIGEST_CONFLICT"));

        MvcResult published = mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/publish", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("version", "1.0.0", "expectedDigest", digest))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("1.0.0"))
                .andExpect(jsonPath("$.trial").value(false))
                .andExpect(jsonPath("$.current").value(false))
                .andExpect(jsonPath("$.resources.length()").value(1))
                .andReturn();
        long versionId = readLong(published, "$.id");

        mockMvc.perform(get(API_PATH + "/skills/{skillId}/versions", skillId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].version").value("1.0.0"));

        mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions/{versionId}/activate", skillId, versionId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current").value(true));
        mockMvc.perform(get(API_PATH + "/skill-mgt/skills/{skillId}", skillId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentVersionId").value((int) versionId));

        MvcResult draftAgain = mockMvc.perform(put(API_PATH + "/skills/{skillId}/draft", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(modelCode, true))))
                .andExpect(status().isOk())
                .andReturn();
        String digestAgain = readString(draftAgain, "$.digest");
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/publish", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("version", "1.0.0", "expectedDigest", digestAgain))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKILL_VERSION_CONFLICT"));

        String tryRunClientRequestId = "try-" + uniqueSuffix();
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/try-run", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "modelCode", modelCode,
                                "input", "hello lifecycle",
                                "clientRequestId", tryRunClientRequestId,
                                "inputValues", List.of(Map.of("name", "topic", "value", "cats"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.output").value(org.hamcrest.Matchers.containsString("Echo")));
        mockMvc.perform(get(API_PATH + "/skills/{skillId}/versions", skillId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        mockMvc.perform(delete(API_PATH + "/skills/{skillId}/draft", skillId).with(mgt()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(API_PATH + "/skills/{skillId}/draft", skillId).with(mgt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_DRAFT_NOT_FOUND"));
    }

    @Test
    void draftValidationReportsIssuesAndRejectsInvalidPublish() throws Exception {
        String modelCode = createModel();
        long skillId = createSkill(mgt(), "validation_skill_" + uniqueSuffix());
        Map<String, Object> invalid = new LinkedHashMap<>();
        invalid.put("systemPrompt", "");
        invalid.put("inputSchemaJson", "not-json");
        invalid.put("outputSchemaJson", "not-json");
        invalid.put("defaultModelCode", "missing-model-" + uniqueSuffix());
        invalid.put("selectableModelCodes", List.of());
        invalid.put("maxOutputTokens", 4096);
        invalid.put("contextWindowTokens", 8192);
        invalid.put("safetyMarginTokens", 1024);
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/validate", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invalid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.issues").isArray());
        MvcResult invalidFields = mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/validate", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invalid)))
                .andReturn();
        List<String> fields = JsonPath.read(invalidFields.getResponse().getContentAsString(), "$.issues[*].field");
        assertThat(fields).contains("systemPrompt", "inputSchemaJson", "outputSchemaJson", "defaultModelCode");

        MvcResult saved = mockMvc.perform(put(API_PATH + "/skills/{skillId}/draft", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(invalid)))
                .andExpect(status().isOk())
                .andReturn();
        String digest = readString(saved, "$.digest");
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/publish", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("version", "1.0.0", "expectedDigest", digest))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SKILL_DRAFT_INVALID"));

        mockMvc.perform(post(API_PATH + "/skill-mgt/skills")
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", "validation_skill_" + uniqueSuffix(), "name", " "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get(API_PATH + "/skills/{skillId}/draft", 9_000_000_000L).with(mgt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_NOT_FOUND"));

        String duplicateCode = "duplicate_skill_" + uniqueSuffix();
        createSkill(mgt(), duplicateCode);
        mockMvc.perform(post(API_PATH + "/skill-mgt/skills")
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", duplicateCode, "name", "Duplicate"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKILL_CODE_CONFLICT"));
    }

    @Test
    void skillIdentityStatusCoverDeleteRestoreAndPublicationModeration() throws Exception {
        long skillId = createSkillWithVisibility(mgt(), "identity_skill_" + uniqueSuffix(), "PUBLIC");
        mockMvc.perform(patch(API_PATH + "/skill-mgt/skills/{skillId}/identity", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "name", "Renamed skill",
                                "description", "Updated",
                                "capabilityDescription", "Capability",
                                "visibility", "PUBLIC",
                                "invocationScope", "ENTRYPOINT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed skill"))
                .andExpect(jsonPath("$.capabilityDescription").value("Capability"));
        mockMvc.perform(post(API_PATH + "/skill-mgt/skills/{skillId}/status", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        mockMvc.perform(post(API_PATH + "/skill-mgt/skills/{skillId}/status", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "INVALID"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(API_PATH + "/skill-mgt/skills/{skillId}/cover", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "coverUrl", "https://cdn.example.com/cover.png",
                                "altText", "Cover",
                                "width", 640,
                                "height", 360))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coverUrl").value("https://cdn.example.com/cover.png"))
                .andExpect(jsonPath("$.coverWidth").value(640));
        mockMvc.perform(post(API_PATH + "/skill-mgt/skills/{skillId}/moderation/unpublish", skillId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("reason", "Policy review"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.moderationReason").value("Policy review"));
        mockMvc.perform(delete(API_PATH + "/skill-mgt/skills/{skillId}", skillId).with(mgt()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/skill-mgt/skills/{skillId}", skillId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedAt").isNotEmpty());
        mockMvc.perform(post(API_PATH + "/skill-mgt/skills/{skillId}/restore", skillId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedAt").doesNotExist())
                .andExpect(jsonPath("$.status").value("DISABLED"));

        mockMvc.perform(get(API_PATH + "/skill-mgt/publication-settings").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowUserPublicSkills").value(true));
        try {
            mockMvc.perform(put(API_PATH + "/skill-mgt/publication-settings").with(mgt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("allowUserPublicSkills", false))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.allowUserPublicSkills").value(false));
        } finally {
            mockMvc.perform(put(API_PATH + "/skill-mgt/publication-settings").with(mgt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("allowUserPublicSkills", true))))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void creatorSkillLifecycleAndOwnershipAreEnforced() throws Exception {
        String subject = "skill-creator-" + uniqueSuffix();
        RequestPostProcessor creator = auth(subject, "skill:manage", "skill:read", "runtime:read", "runtime:execute");
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(creator))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me, "$.id");
        String code = "creator_skill_" + uniqueSuffix();
        long skillId = createSkill(creator, code);
        String modelCode = createModel();

        mockMvc.perform(get(API_PATH + "/runtime/creator/skills").with(creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.code == '" + code + "')]").exists());
        MvcResult draft = mockMvc.perform(put(API_PATH + "/runtime/creator/skills/{skillId}/draft", skillId)
                        .with(creator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(modelCode, false))))
                .andExpect(status().isOk())
                .andReturn();
        String digest = readString(draft, "$.digest");
        mockMvc.perform(post(API_PATH + "/runtime/creator/skills/{skillId}/draft/validate", skillId)
                        .with(creator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(modelCode, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
        MvcResult published = mockMvc.perform(
                        post(API_PATH + "/runtime/creator/skills/{skillId}/draft/publish", skillId)
                        .with(creator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("version", "1.0.0", "expectedDigest", digest))))
                .andExpect(status().isOk())
                .andReturn();
        long versionId = readLong(published, "$.id");
        mockMvc.perform(post(
                        API_PATH + "/runtime/creator/skills/{skillId}/versions/{versionId}/activate",
                        skillId, versionId).with(creator))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current").value(true));
        mockMvc.perform(post(API_PATH + "/runtime/creator/skills/{skillId}/status", skillId)
                        .with(creator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "DISABLED"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));
        mockMvc.perform(patch(API_PATH + "/runtime/creator/skills/{skillId}/identity", skillId)
                        .with(creator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("name", "Creator Renamed", "visibility", "PRIVATE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Creator Renamed"));

        long mgtSkillId = createSkill(mgt(), "mgt_owned_" + uniqueSuffix());
        mockMvc.perform(get(API_PATH + "/runtime/creator/skills/{skillId}/draft", mgtSkillId)
                        .with(creator))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SKILL_ACCESS_DENIED"));

        try {
            mockMvc.perform(put(API_PATH + "/skill-mgt/publication-settings").with(mgt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("allowUserPublicSkills", false))))
                    .andExpect(status().isOk());
            mockMvc.perform(patch(API_PATH + "/runtime/creator/skills/{skillId}/identity", skillId)
                            .with(creator)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("name", "Creator Renamed", "visibility", "PUBLIC"))))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("SKILL_PUBLICATION_DISABLED"));
        } finally {
            mockMvc.perform(put(API_PATH + "/skill-mgt/publication-settings").with(mgt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("allowUserPublicSkills", true))))
                    .andExpect(status().isOk());
        }
        assertThat(userId).isPositive();
    }

    @Test
    void dependencyOptionsLabelsAndVersionDependenciesArePersisted() throws Exception {
        String modelCode = createModel();
        String childCode = "dependency_child_" + uniqueSuffix();
        long childId = createSkill(mgt(), childCode);
        MvcResult childDraft = mockMvc.perform(put(API_PATH + "/skills/{skillId}/draft", childId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(draftBody(modelCode, false))))
                .andExpect(status().isOk())
                .andReturn();
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/publish", childId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(childDraft, "$.digest")))))
                .andExpect(status().isOk());
        mockMvc.perform(get(API_PATH + "/skills/{skillId}/versions", childId).with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].version").value("1.0.0"));
        MvcResult childVersions = mockMvc.perform(get(API_PATH + "/skills/{skillId}/versions", childId)
                        .with(mgt()))
                .andReturn();
        long childVersionId = readLong(childVersions, "$.items[0].id");

        long parentId = createSkill(mgt(), "dependency_parent_" + uniqueSuffix());
        mockMvc.perform(get(API_PATH + "/skill-mgt/dependency-options")
                        .param("parentSkillId", Long.toString(parentId))
                        .param("keyword", childCode)
                        .with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.skillId == " + childId + ")]").exists());
        mockMvc.perform(get(API_PATH + "/skill-mgt/dependency-version-options")
                        .param("childSkillId", Long.toString(childId))
                        .with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].versionId").value((int) childVersionId));
        mockMvc.perform(post(API_PATH + "/skill-mgt/dependency-labels")
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("versionIds", List.of(childVersionId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].versionId").value((int) childVersionId))
                .andExpect(jsonPath("$[0].version").value("1.0.0"));

        Map<String, Object> body = draftBody(modelCode, false);
        body.put("dependencies", List.of(Map.of(
                "relationKey", "child",
                "childSkillId", childId,
                "childVersionId", childVersionId,
                "required", true)));
        MvcResult parentDraft = mockMvc.perform(put(API_PATH + "/skills/{skillId}/draft", parentId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isOk())
                .andReturn();
        mockMvc.perform(post(API_PATH + "/skills/{skillId}/draft/publish", parentId)
                        .with(mgt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "version", "1.0.0",
                                "expectedDigest", readString(parentDraft, "$.digest")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dependencies.length()").value(1))
                .andExpect(jsonPath("$.dependencies[0].relationKey").value("child"))
                .andExpect(jsonPath("$.dependencies[0].childVersionId").value((int) childVersionId));
    }

    @Test
    void permissionsAreSeededAndMgtEndpointsAreGuarded() throws Exception {
        Map<String, Object> permission = jdbcTemplate.queryForMap(
                "select id from rh_identity_permission where code = 'runtime:execute'");
        assertThat(((Number) permission.get("id")).longValue()).isEqualTo(34L);
        List<Long> mgtPermissions = jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = 2 "
                        + "and permission_id between 30 and 34 order by permission_id",
                Long.class);
        assertThat(mgtPermissions).containsExactly(30L, 31L, 32L, 33L, 34L);
        List<Long> userPermissions = jdbcTemplate.queryForList(
                "select permission_id from rh_identity_role_permission where role_id = 1 "
                        + "and permission_id between 30 and 34 order by permission_id",
                Long.class);
        assertThat(userPermissions).containsExactly(32L, 34L);

        mockMvc.perform(get(API_PATH + "/skill-mgt/skills"))
                .andExpect(status().isUnauthorized());
        RequestPostProcessor reader = auth("skill-reader-" + uniqueSuffix(), "skill:read");
        mockMvc.perform(get(API_PATH + "/skill-mgt/skills").with(reader))
                .andExpect(status().isOk());
        mockMvc.perform(post(API_PATH + "/skill-mgt/skills")
                        .with(reader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("code", "denied_" + uniqueSuffix(), "name", "Denied"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(API_PATH + "/skill-mgt/runs").with(reader))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/skill-mgt/runs").with(mgt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
        RequestPostProcessor noRead = auth("skill-no-read-" + uniqueSuffix());
        mockMvc.perform(get(API_PATH + "/skill-mgt/model-options").with(noRead))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(API_PATH + "/skill-mgt/model-options").with(reader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void styleAnalysisIsIdempotentAndOwnerScoped() throws Exception {
        RequestPostProcessor actor = auth("style-user-" + uniqueSuffix(), "skill:read", "skill:execute");
        String requestId = "req-" + uniqueSuffix();
        MvcResult submitted = mockMvc.perform(post(API_PATH + "/style-analysis")
                        .with(actor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "imageUrl", "https://cdn.example.com/style.png",
                                "requestId", requestId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.requestId").value(requestId))
                .andReturn();
        long taskId = readLong(submitted, "$.id");
        mockMvc.perform(post(API_PATH + "/style-analysis")
                        .with(actor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "imageUrl", "https://cdn.example.com/style.png",
                                "requestId", requestId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) taskId));
        mockMvc.perform(post(API_PATH + "/style-analysis")
                        .with(actor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "imageUrl", "https://cdn.example.com/other.png",
                                "requestId", requestId))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STYLE_ANALYSIS_REQUEST_CONFLICT"));
        mockMvc.perform(get(API_PATH + "/style-analysis/active").with(actor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) taskId));
        mockMvc.perform(get(API_PATH + "/style-analysis/{taskId}", taskId).with(actor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value(requestId));
        mockMvc.perform(get(API_PATH + "/style-analysis/{taskId}", taskId)
                        .with(auth("style-other-" + uniqueSuffix(), "skill:read")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STYLE_ANALYSIS_NOT_FOUND"));
        mockMvc.perform(post(API_PATH + "/style-analysis")
                        .with(actor)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("imageUrl", "https://cdn.example.com/a.png", "requestId", "bad id"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private Map<String, Object> draftBody(String modelCode, boolean requireTopic) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("systemPrompt", "You are a lifecycle test skill.");
        body.put("skillMarkdown", "Lifecycle test markdown");
        body.put("inputSchemaJson", requireTopic
                ? "{\"type\":\"object\",\"required\":[\"topic\"]}"
                : "{\"type\":\"object\"}");
        body.put("outputSchemaJson", "{\"type\":\"object\"}");
        body.put("defaultModelCode", modelCode);
        body.put("selectableModelCodes", List.of(modelCode));
        body.put("maxOutputTokens", 4096);
        body.put("contextWindowTokens", 8192);
        body.put("safetyMarginTokens", 1024);
        body.put("resources", List.of(Map.of(
                "path", "references/guide.md",
                "contentType", "text/markdown",
                "content", "Guide content")));
        body.put("dependencies", List.of());
        return body;
    }

    private long createSkill(RequestPostProcessor caller, String code) throws Exception {
        return createSkillWithVisibility(caller, code, "PRIVATE");
    }

    private long createSkillWithVisibility(
            RequestPostProcessor caller, String code, String visibility) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("name", "Skill " + code);
        body.put("description", "Lifecycle skill");
        body.put("capabilityDescription", "Capability");
        body.put("visibility", visibility);
        body.put("invocationScope", "ENTRYPOINT");
        MvcResult result = mockMvc.perform(post(API_PATH + "/skill-mgt/skills")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
        return readLong(result, "$.id");
    }

    private String createModel() {
        String suffix = uniqueSuffix();
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Lifecycle provider",
                TEST_PROTOCOL,
                "http://provider.invalid",
                null,
                true,
                Instant.now()));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "lifecycle-model-" + suffix,
                "Lifecycle test model",
                "TEXT",
                new BigDecimal("0.0000"),
                true,
                Instant.now()));
        return model.getModelCode();
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private static RequestPostProcessor mgt() {
        return mgtAuth(
                MGT,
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

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        TextProviderClient lifecycleTextProviderClient() {
            return new TextProviderClient() {
                @Override
                public String protocol() {
                    return TEST_PROTOCOL;
                }

                @Override
                public TextProviderResult complete(TextProviderRequest request) {
                    return new TextProviderResult(
                            "Echo " + request.messages().getLast().content());
                }
            };
        }
    }
}

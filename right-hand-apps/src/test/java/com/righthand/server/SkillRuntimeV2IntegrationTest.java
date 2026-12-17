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
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.skill.service.SkillExecutionService;
import com.righthand.skill.service.SkillRunRecoveryService;
import com.righthand.skill.service.SkillRunView;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SkillRuntimeV2IntegrationTest.TestTextProviderConfiguration.class)
class SkillRuntimeV2IntegrationTest {
    private static final String READ = "skill:read";
    private static final String EXECUTE = "skill:execute";
    private static final String MANAGE = "skill:manage";
    private static final String BILLING_READ = "billing:read";
    private static final String RECORDING_PROTOCOL = "test-skill-v2-record";
    private static final String FAILING_PROTOCOL = "test-skill-v2-fail-after";
    private static final String BLOCKING_PROTOCOL = "test-skill-v2-block";
    private static final String TIMEOUT_MESSAGE = "Skill run timed out before completion.";
    private static final String CANCELLED_MESSAGE = "Skill run was cancelled.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private SkillExecutionService skillExecutionService;

    @Autowired
    private SkillRunRecoveryService recoveryService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RecordingV2TextProviderClient recordingProvider;

    @Autowired
    private FailingAfterV2TextProviderClient failingProvider;

    @Autowired
    private BlockingV2TextProviderClient blockingProvider;

    @Test
    void resourceCrudEnforcesPermissionsHashesAndVersionScope() throws Exception {
        TestActor manager = createActor("skill-v2-resource-manager", MANAGE);
        TestActor reader = createActor("skill-v2-resource-reader", READ);
        VersionDefinition version = createVersion(manager.caller(), "{\"instructions\":\"Use references\"}");
        VersionDefinition otherVersion = createVersion(manager.caller(), "{\"instructions\":\"Other version\"}");
        String content = "# Guide\nAlways cite sources.";
        String sha256 = sha256Hex(content);
        String path = "references/guide.md";

        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/resources", version.id())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resourceBody(path, "text/markdown", content)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        expectForbidden(post(API_PATH + "/skill-versions/{versionId}/resources", version.id())
                .with(reader.caller())
                .contentType(MediaType.APPLICATION_JSON)
                .content(resourceBody(path, "text/markdown", content)));
        expectForbidden(get(API_PATH + "/skill-versions/{versionId}/resources", version.id()).with(manager.caller()));

        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/resources", version.id())
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resourceBody(path, "text/markdown", content)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.contentType").value("text/markdown"))
                .andExpect(jsonPath("$.size").value(content.length()))
                .andExpect(jsonPath("$.sha256").value(sha256))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.content").doesNotExist())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long resourceId = readLong(createdBody, "$.id");
        assertThat(created.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/skill-versions/" + version.id() + "/resources/" + resourceId);

        mockMvc.perform(get(API_PATH + "/skill-versions/{versionId}/resources", version.id())
                        .param("page", "0")
                        .param("size", "20")
                        .with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) resourceId))
                .andExpect(jsonPath("$.items[0].path").value(path))
                .andExpect(jsonPath("$.items[0].contentType").value("text/markdown"))
                .andExpect(jsonPath("$.items[0].size").value(content.length()))
                .andExpect(jsonPath("$.items[0].sha256").value(sha256))
                .andExpect(jsonPath("$.items[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$.items[0].content").doesNotExist())
                .andExpect(jsonPath("$.data").doesNotExist());
        mockMvc.perform(get(API_PATH + "/skill-versions/{versionId}/resources", version.id())
                        .param("page", "-1")
                        .with(reader.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/skill-versions/{versionId}/resources/{resourceId}", version.id(), resourceId)
                        .with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) resourceId))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.content").value(content))
                .andExpect(jsonPath("$.sha256").value(sha256));
        expectForbidden(get(API_PATH + "/skill-versions/{versionId}/resources/{resourceId}", version.id(), resourceId)
                .with(manager.caller()));

        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/resources", version.id())
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resourceBody(path, "text/markdown", content)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKILL_RESOURCE_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        MvcResult otherCreated = addResource(manager.caller(), otherVersion.id(), path, "text/markdown", content);
        long otherResourceId = readLong(otherCreated.getResponse().getContentAsString(), "$.id");
        assertThat(otherResourceId).isNotEqualTo(resourceId);
        mockMvc.perform(get(API_PATH + "/skill-versions/{versionId}/resources/{resourceId}", version.id(), otherResourceId)
                        .with(reader.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_RESOURCE_NOT_FOUND"));
        mockMvc.perform(delete(API_PATH + "/skill-versions/{versionId}/resources/{resourceId}", version.id(), otherResourceId)
                        .with(manager.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_RESOURCE_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/skill-versions/{versionId}/resources", otherVersion.id()).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) otherResourceId));

        long missingVersionId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_skill_version", Long.class) + 100000L;
        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/resources", missingVersionId)
                        .with(manager.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resourceBody(path, "text/markdown", content)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_VERSION_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/skill-versions/{versionId}/resources", missingVersionId).with(reader.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_VERSION_NOT_FOUND"));

        expectForbidden(delete(API_PATH + "/skill-versions/{versionId}/resources/{resourceId}", version.id(), resourceId)
                .with(reader.caller()));
        mockMvc.perform(delete(API_PATH + "/skill-versions/{versionId}/resources/{resourceId}", version.id(), resourceId)
                        .with(manager.caller()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(API_PATH + "/skill-versions/{versionId}/resources/{resourceId}", version.id(), resourceId)
                        .with(reader.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_RESOURCE_NOT_FOUND"));
        mockMvc.perform(delete(API_PATH + "/skill-versions/{versionId}/resources/{resourceId}", version.id(), resourceId)
                        .with(manager.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_RESOURCE_NOT_FOUND"));
        mockMvc.perform(get(API_PATH + "/skill-versions/{versionId}/resources", version.id()).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void resourcePathTraversalAndContentLimitsAreRejected() throws Exception {
        TestActor manager = createActor("skill-v2-resource-validation", MANAGE);
        TestActor reader = createActor("skill-v2-resource-validation-reader", READ);
        VersionDefinition version = createVersion(manager.caller(), "{}");
        String[] invalidPaths = {
            "/etc/passwd",
            "../secret.txt",
            "a/../b.txt",
            "a/./b.txt",
            "a//b.txt",
            "a/b/",
            "a\\b.txt",
            "..",
            "."
        };
        for (String invalidPath : invalidPaths) {
            mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/resources", version.id())
                            .with(manager.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(resourceBody(invalidPath, "text/plain", "content")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_SKILL_RESOURCE_PATH"))
                    .andExpect(jsonPath("$.traceId").isNotEmpty());
        }
        assertValidation(post(API_PATH + "/skill-versions/{versionId}/resources", version.id()),
                manager.caller(), resourceBody("", "text/plain", "content"), "path");
        assertValidation(post(API_PATH + "/skill-versions/{versionId}/resources", version.id()),
                manager.caller(), resourceBody("a".repeat(513), "text/plain", "content"), "path");
        assertValidation(post(API_PATH + "/skill-versions/{versionId}/resources", version.id()),
                manager.caller(), resourceBody("valid.txt", "text/plain", "a".repeat(262145)), "content");
        assertValidation(post(API_PATH + "/skill-versions/{versionId}/resources", version.id()),
                manager.caller(), resourceBody("valid.txt", " ", "content"), "contentType");

        mockMvc.perform(get(API_PATH + "/skill-versions/{versionId}/resources", version.id()).with(reader.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        String maximumContent = "a".repeat(262144);
        MvcResult maximum = addResource(manager.caller(), version.id(), "large.txt", "text/plain", maximumContent);
        String maximumBody = maximum.getResponse().getContentAsString();
        assertThat(readLong(maximumBody, "$.size")).isEqualTo(262144L);
        assertThat(JsonPath.read(maximumBody, "$.sha256").toString()).isEqualTo(sha256Hex(maximumContent));
    }

    @Test
    void resourcesAreIncludedInSystemPromptWithInstructions() throws Exception {
        TestActor manager = createActor("skill-v2-resource-prompt-manager", MANAGE);
        TestActor actor = createActor("skill-v2-resource-prompt", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "10.0000");
        VersionDefinition version = createVersion(
                manager.caller(), "{\"instructions\":\"Use the reference files.\"}");
        addResource(
                manager.caller(), version.id(), "references/guide.md", "text/markdown", "Always cite sources.");
        addResource(manager.caller(), version.id(), "notes/extra.txt", "text/plain", "Extra note");
        String input = "Summarize the topic";

        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(model.modelCode(), input, "resource-prompt-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        List<RecordedCall> calls = recordingProvider.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        RecordedCall call = calls.getFirst();
        assertThat(call.transactionActive()).isFalse();
        assertThat(call.request().messages()).hasSize(2);
        String systemPrompt = call.request().messages().get(0).content();
        assertThat(systemPrompt)
                .contains("Use the reference files.")
                .contains("references/guide.md")
                .contains("Always cite sources.")
                .contains("notes/extra.txt")
                .contains("Extra note");
        assertThat(systemPrompt.indexOf("notes/extra.txt"))
                .isLessThan(systemPrompt.indexOf("references/guide.md"));
        assertThat(call.request().messages().get(1))
                .isEqualTo(new TextProviderMessage("user", input));
        assertThat((String) JsonPath.read(createdBody, "$.output")).isEqualTo(call.response());
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, runId, "10.0000", "SETTLE", "FREEZE");
    }

    @Test
    void multiStepRunExecutesInOrderPersistsStepsAndSettlesFixedCost() throws Exception {
        TestActor manager = createActor("skill-v2-steps-manager", MANAGE);
        TestActor actor = createActor("skill-v2-steps", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "25.0000");
        String manifest = "{\"instructions\":\"Base instructions\",\"steps\":["
                + "{\"instruction\":\"Gather facts.\"},\"Write the answer.\"]}";
        VersionDefinition version = createVersion(manager.caller(), manifest);
        addResource(manager.caller(), version.id(), "reference.txt", "text/plain", "Reference content");
        String input = "Explain the process";
        String clientRequestId = "steps-" + uniqueSuffix();

        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(model.modelCode(), input, clientRequestId)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.currentStep").value(2))
                .andExpect(jsonPath("$.totalSteps").value(2))
                .andExpect(jsonPath("$.steps.length()").value(2))
                .andExpect(jsonPath("$.steps[0].stepNo").value(1))
                .andExpect(jsonPath("$.steps[0].instruction").value("Gather facts."))
                .andExpect(jsonPath("$.steps[0].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.steps[1].stepNo").value(2))
                .andExpect(jsonPath("$.steps[1].instruction").value("Write the answer."))
                .andExpect(jsonPath("$.steps[1].status").value("SUCCEEDED"))
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        assertThat(created.getResponse().getHeader("Location")).endsWith(API_PATH + "/skill-runs/" + runId);
        List<RecordedCall> calls = recordingProvider.callsFor(model.modelCode());
        assertThat(calls).hasSize(2);
        RecordedCall firstCall = calls.get(0);
        RecordedCall secondCall = calls.get(1);
        assertThat(firstCall.transactionActive()).isFalse();
        assertThat(secondCall.transactionActive()).isFalse();
        assertThat(firstCall.request().messages()).hasSize(2);
        assertThat(firstCall.request().messages().get(0).role()).isEqualTo("system");
        assertThat(firstCall.request().messages().get(0).content())
                .contains("Base instructions")
                .contains("reference.txt")
                .contains("Reference content");
        assertThat(firstCall.request().messages().get(1).content())
                .contains(input)
                .contains("Gather facts.");
        assertThat(secondCall.request().messages()).hasSize(4);
        assertThat(secondCall.request().messages().get(2))
                .isEqualTo(new TextProviderMessage("assistant", firstCall.response()));
        assertThat(secondCall.request().messages().get(3).content())
                .contains("Write the answer.");
        assertThat(secondCall.request().messages().get(1).content()).contains(input);
        String output = (String) JsonPath.read(createdBody, "$.output");
        assertThat(output).isEqualTo(secondCall.response());
        assertThat((String) JsonPath.read(createdBody, "$.steps[0].output")).isEqualTo(firstCall.response());
        assertThat((String) JsonPath.read(createdBody, "$.steps[1].output")).isEqualTo(secondCall.response());
        assertThat(createdBody).contains("\"missingInputs\":[]");

        List<Map<String, Object>> stepRows = jdbcTemplate.queryForList(
                "select step_no, instruction, output_text, status, error_code from rh_skill_run_step "
                        + "where run_id = ? order by step_no",
                runId);
        assertThat(stepRows).hasSize(2);
        assertThat(((Number) stepRows.get(0).get("step_no")).intValue()).isEqualTo(1);
        assertThat(stepRows.get(0).get("instruction")).isEqualTo("Gather facts.");
        assertThat(stepRows.get(0).get("output_text")).isEqualTo(firstCall.response());
        assertThat(stepRows.get(0).get("status")).isEqualTo("SUCCEEDED");
        assertThat(stepRows.get(0).get("error_code")).isNull();
        assertThat(((Number) stepRows.get(1).get("step_no")).intValue()).isEqualTo(2);
        assertThat(stepRows.get(1).get("instruction")).isEqualTo("Write the answer.");
        assertThat(stepRows.get(1).get("output_text")).isEqualTo(secondCall.response());
        assertThat(stepRows.get(1).get("status")).isEqualTo("SUCCEEDED");
        assertThat(runState(runId)).isEqualTo("SUCCEEDED/SETTLED");
        Map<String, Object> progress = jdbcTemplate.queryForMap(
                "select current_step, total_steps from rh_skill_run where id = ?", runId);
        assertThat(((Number) progress.get("current_step")).intValue()).isEqualTo(2);
        assertThat(((Number) progress.get("total_steps")).intValue()).isEqualTo(2);
        assertAccount(actor, "75.0000", "0.0000");
        assertLedger(actor, runId, "25.0000", "SETTLE", "FREEZE");
        assertLedgerTotal(actor, 2);
    }

    @Test
    void multiStepFailurePersistsCompletedStepsRefundsAndStops() throws Exception {
        TestActor manager = createActor("skill-v2-step-failure-manager", MANAGE);
        TestActor actor = createActor("skill-v2-step-failure", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "40.0000");
        ModelDefinition model = createModel(FAILING_PROTOCOL, "20.0000");
        failingProvider.configure(1);
        VersionDefinition version = createVersion(
                manager.caller(),
                "{\"steps\":[\"First step\",\"Second step\",\"Third step\"]}");

        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(model.modelCode(), "Fail midway", "step-fail-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("PROVIDER_REQUEST_FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("Text provider request failed (HTTP 503)."))
                .andExpect(jsonPath("$.currentStep").value(2))
                .andExpect(jsonPath("$.totalSteps").value(3))
                .andExpect(jsonPath("$.steps.length()").value(2))
                .andExpect(jsonPath("$.steps[0].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.steps[0].output").value("Step output 1"))
                .andExpect(jsonPath("$.steps[1].status").value("FAILED"))
                .andExpect(jsonPath("$.steps[1].errorCode").value("PROVIDER_REQUEST_FAILED"))
                .andExpect(jsonPath("$.steps[1].errorMessage").value("Text provider request failed (HTTP 503)."))
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        assertThat((Object) JsonPath.read(createdBody, "$.output")).isNull();
        assertThat((Object) JsonPath.read(createdBody, "$.steps[1].output")).isNull();
        assertThat(failingProvider.callCount()).isEqualTo(2);
        assertThat(count("select count(*) from rh_skill_run_step where run_id = ?", runId)).isEqualTo(2);
        assertThat(count(
                "select count(*) from rh_skill_run_step where run_id = ? and status = 'SUCCEEDED'", runId))
                .isEqualTo(1);
        assertThat(count(
                "select count(*) from rh_skill_run_step where run_id = ? and status = 'FAILED'", runId))
                .isEqualTo(1);
        assertThat(runState(runId)).isEqualTo("FAILED/REFUNDED");
        assertAccount(actor, "40.0000", "0.0000");
        assertLedger(actor, runId, "20.0000", "REFUND", "FREEZE");
        assertLedgerTotal(actor, 2);
    }

    @Test
    void invalidStepAndInputManifestShapesAreRejectedBeforeBillingOrProviderCall() throws Exception {
        TestActor manager = createActor("skill-v2-manifest-shapes-manager", MANAGE);
        TestActor actor = createActor("skill-v2-manifest-shapes", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "20.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "5.0000");
        String[] invalidManifests = {
            "{\"steps\":\"not-an-array\"}",
            "{\"steps\":[42]}",
            "{\"steps\":[{\"instruction\":\" \"}]}",
            "{\"steps\":[{\"other\":\"value\"}]}",
            "{\"requiredInputs\":\"topic\"}",
            "{\"requiredInputs\":[{\"name\":\"\"}]}",
            "{\"requiredInputs\":[{\"name\":\"topic\"},{\"name\":\"topic\"}]}",
            "{\"requiredInputs\":[{\"name\":\"topic\",\"required\":\"yes\"}]}"
        };
        for (int index = 0; index < invalidManifests.length; index++) {
            VersionDefinition version = createVersion(manager.caller(), invalidManifests[index]);
            mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                            .with(actor.caller())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(runBody(model.modelCode(), "Invalid manifest", "invalid-" + index + "-" + uniqueSuffix())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_SKILL_MANIFEST"))
                    .andExpect(jsonPath("$.traceId").isNotEmpty());
            assertThat(count("select count(*) from rh_skill_run where skill_version_id = ?", version.id())).isZero();
        }
        assertThat(recordingProvider.callsFor(model.modelCode())).isEmpty();
        assertAccount(actor, "20.0000", "0.0000");
        assertLedgerTotal(actor, 0);
    }

    @Test
    void requiredInputsWaitWithoutChargeAndProvideInputCompletesOnce() throws Exception {
        TestActor manager = createActor("skill-v2-waiting-manager", MANAGE);
        TestActor actor = createActor("skill-v2-waiting", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "25.0000");
        String manifest = "{\"instructions\":\"Research carefully\",\"requiredInputs\":["
                + "{\"name\":\"topic\",\"description\":\"What to research\",\"required\":true},"
                + "{\"name\":\"audience\",\"description\":\"Who reads it\",\"required\":true}]}";
        VersionDefinition version = createVersion(manager.caller(), manifest);
        String clientRequestId = "waiting-" + uniqueSuffix();
        String body = runBody(model.modelCode(), "Explain energy", clientRequestId);

        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"))
                .andExpect(jsonPath("$.billingStatus").value("UNBILLED"))
                .andExpect(jsonPath("$.output").doesNotExist())
                .andExpect(jsonPath("$.currentStep").value(0))
                .andExpect(jsonPath("$.totalSteps").value(1))
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        assertThat((List<String>) JsonPath.read(createdBody, "$.missingInputs"))
                .containsExactly("topic", "audience");
        assertThat((List<Object>) JsonPath.read(createdBody, "$.steps")).isEmpty();
        assertThat(created.getResponse().getHeader("Location")).endsWith(API_PATH + "/skill-runs/" + runId);
        assertThat(runState(runId)).isEqualTo("WAITING_INPUT/UNBILLED");
        assertThat(recordingProvider.callsFor(model.modelCode())).isEmpty();
        assertAccount(actor, "100.0000", "0.0000");
        assertLedgerTotal(actor, 0);

        mockMvc.perform(get(API_PATH + "/skill-runs/{runId}", runId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"))
                .andExpect(jsonPath("$.missingInputs.length()").value(2));

        MvcResult partial = mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/provide-input", runId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(provideBody(List.of(inputValue("topic", "Solar power")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"))
                .andExpect(jsonPath("$.missingInputs.length()").value(1))
                .andReturn();
        assertThat((List<String>) JsonPath.read(
                partial.getResponse().getContentAsString(), "$.missingInputs"))
                .containsExactly("audience");
        assertThat(jdbcTemplate.queryForObject(
                "select input_values_json from rh_skill_run where id = ?", String.class, runId))
                .contains("Solar power");
        assertThat(runState(runId)).isEqualTo("WAITING_INPUT/UNBILLED");
        assertThat(recordingProvider.callsFor(model.modelCode())).isEmpty();
        assertAccount(actor, "100.0000", "0.0000");
        assertLedgerTotal(actor, 0);

        MvcResult completed = mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/provide-input", runId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(provideBody(List.of(inputValue("audience", "Students")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.missingInputs.length()").value(0))
                .andReturn();
        String completedBody = completed.getResponse().getContentAsString();
        List<RecordedCall> calls = recordingProvider.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        String systemPrompt = calls.getFirst().request().messages().get(0).content();
        String userPrompt = calls.getFirst().request().messages().get(1).content();
        assertThat(systemPrompt).isEqualTo("Research carefully");
        assertThat(userPrompt)
                .contains("Explain energy")
                .contains("Solar power")
                .contains("Students");
        String output = (String) JsonPath.read(completedBody, "$.output");
        assertThat(output).isEqualTo(calls.getFirst().response());
        assertThat((List<String>) JsonPath.read(completedBody, "$.inputValues[*].name"))
                .containsExactlyInAnyOrder("topic", "audience");
        assertThat(readDecimal(completedBody, "$.actualCost")).isEqualByComparingTo("25.0000");
        assertAccount(actor, "75.0000", "0.0000");
        assertLedger(actor, runId, "25.0000", "SETTLE", "FREEZE");
        assertLedgerTotal(actor, 2);
        assertThat(count("select count(*) from rh_skill_run_step where run_id = ?", runId)).isZero();

        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/provide-input", runId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(provideBody(List.of(inputValue("audience", "Different value")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.output").value(output));
        assertThat(recordingProvider.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
        assertLedgerTotal(actor, 2);

        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", created.getResponse().getHeader("Location")))
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertThat(recordingProvider.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
        assertLedgerTotal(actor, 2);
    }

    @Test
    void createRunWithInputValuesExecutesOnceAndReplayDoesNotRecharge() throws Exception {
        TestActor manager = createActor("skill-v2-input-create-manager", MANAGE);
        TestActor actor = createActor("skill-v2-input-create", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "30.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "20.0000");
        VersionDefinition version = createVersion(
                manager.caller(),
                "{\"requiredInputs\":[{\"name\":\"topic\",\"required\":true}]}");
        String clientRequestId = "input-create-" + uniqueSuffix();
        String body = runBody(
                model.modelCode(),
                "Write about oceans",
                clientRequestId,
                List.of(inputValue("topic", "Ocean currents")));

        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.missingInputs.length()").value(0))
                .andExpect(jsonPath("$.inputValues[0].name").value("topic"))
                .andExpect(jsonPath("$.inputValues[0].value").value("Ocean currents"))
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        List<RecordedCall> calls = recordingProvider.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        assertThat(calls.getFirst().request().messages().get(1).content())
                .contains("Write about oceans")
                .contains("Ocean currents");
        assertAccount(actor, "10.0000", "0.0000");
        assertLedger(actor, runId, "20.0000", "SETTLE", "FREEZE");
        assertLedgerTotal(actor, 2);

        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertThat(recordingProvider.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "10.0000", "0.0000");
        assertLedgerTotal(actor, 2);

        String tooLongClientRequestId = "too-long-value-" + uniqueSuffix();
        assertValidation(post(API_PATH + "/skill-versions/{versionId}/runs", version.id()),
                actor.caller(),
                runBody(
                        model.modelCode(),
                        "Too long",
                        tooLongClientRequestId,
                        List.of(inputValue("topic", "a".repeat(2001)))),
                "inputValues[0].value");
        assertThat(count(
                "select count(*) from rh_skill_run where owner_user_id = ? and client_request_id = ?",
                actor.userId(),
                tooLongClientRequestId)).isZero();
        assertThat(recordingProvider.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "10.0000", "0.0000");
        assertLedgerTotal(actor, 2);
    }

    @Test
    void provideInputEnforcesAccessAndInputLimits() throws Exception {
        TestActor manager = createActor("skill-v2-provide-manager", MANAGE);
        TestActor owner = createActor("skill-v2-provide-owner", READ, EXECUTE, BILLING_READ);
        TestActor other = createActor("skill-v2-provide-other", READ, EXECUTE, BILLING_READ);
        TestActor nobody = createActor("skill-v2-provide-nobody", READ);
        fundAccount(owner, "60.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "10.0000");
        VersionDefinition version = createVersion(
                manager.caller(),
                "{\"requiredInputs\":[{\"name\":\"topic\",\"required\":true}]}");
        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(model.modelCode(), "Clarify input", "provide-access-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"))
                .andReturn();
        long runId = readLong(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/provide-input", runId)
                        .with(other.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(provideBody(List.of(inputValue("topic", "Forged")))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SKILL_RUN_ACCESS_DENIED"));
        expectForbidden(post(API_PATH + "/skill-runs/{runId}/provide-input", runId)
                .with(nobody.caller())
                .contentType(MediaType.APPLICATION_JSON)
                .content(provideBody(List.of(inputValue("topic", "Denied")))));
        long missingRunId = jdbcTemplate.queryForObject("select coalesce(max(id), 0) from rh_skill_run", Long.class)
                + 100000L;
        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/provide-input", missingRunId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(provideBody(List.of(inputValue("topic", "Missing")))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_RUN_NOT_FOUND"));
        assertValidation(post(API_PATH + "/skill-runs/{runId}/provide-input", runId),
                owner.caller(),
                provideBody(List.of(inputValue("topic", "a".repeat(2001)))),
                "values[0].value");
        assertThat(runState(runId)).isEqualTo("WAITING_INPUT/UNBILLED");
        assertThat(recordingProvider.callsFor(model.modelCode())).isEmpty();
        assertAccount(owner, "60.0000", "0.0000");
        assertLedgerTotal(owner, 0);

        String maximumValue = "v".repeat(2000);
        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/provide-input", runId)
                        .with(auth("mgt-subject", READ, EXECUTE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(provideBody(List.of(inputValue("topic", maximumValue)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.ownerUserId").value((int) owner.userId()))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"));
        List<RecordedCall> calls = recordingProvider.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        assertThat(calls.getFirst().request().messages().get(1).content()).contains(maximumValue);
        assertAccount(owner, "50.0000", "0.0000");
        assertLedger(owner, runId, "10.0000", "SETTLE", "FREEZE");
        assertLedgerTotal(owner, 2);
    }

    @Test
    void cancelWaitingInputRunLeavesNoChargeAndBlocksLaterExecution() throws Exception {
        TestActor manager = createActor("skill-v2-cancel-waiting-manager", MANAGE);
        TestActor owner = createActor("skill-v2-cancel-waiting", READ, EXECUTE, BILLING_READ);
        TestActor other = createActor("skill-v2-cancel-waiting-other", READ, EXECUTE);
        TestActor nobody = createActor("skill-v2-cancel-waiting-nobody", READ);
        fundAccount(owner, "50.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "10.0000");
        VersionDefinition version = createVersion(
                manager.caller(),
                "{\"requiredInputs\":[{\"name\":\"topic\",\"required\":true}]}");
        String body = runBody(model.modelCode(), "Cancel waiting", "cancel-waiting-" + uniqueSuffix());
        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"))
                .andReturn();
        long runId = readLong(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", runId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SKILL_RUN_ACCESS_DENIED"));
        expectForbidden(post(API_PATH + "/skill-runs/{runId}/cancel", runId).with(nobody.caller()));
        long missingRunId = jdbcTemplate.queryForObject("select coalesce(max(id), 0) from rh_skill_run", Long.class)
                + 100000L;
        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", missingRunId).with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_RUN_NOT_FOUND"));

        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", runId).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.billingStatus").value("UNBILLED"))
                .andExpect(jsonPath("$.errorCode").value("SKILL_RUN_CANCELLED"))
                .andExpect(jsonPath("$.errorMessage").value(CANCELLED_MESSAGE))
                .andExpect(jsonPath("$.output").doesNotExist());
        OffsetDateTime cancelledUpdatedAt = runUpdatedAt(runId);
        assertThat(runState(runId)).isEqualTo("CANCELLED/UNBILLED");
        assertThat(recordingProvider.callsFor(model.modelCode())).isEmpty();
        assertAccount(owner, "50.0000", "0.0000");
        assertLedgerTotal(owner, 0);

        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", runId).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.billingStatus").value("UNBILLED"));
        assertThat(runUpdatedAt(runId)).isEqualTo(cancelledUpdatedAt);
        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/provide-input", runId)
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(provideBody(List.of(inputValue("topic", "Too late")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(recordingProvider.callsFor(model.modelCode())).isEmpty();
        assertAccount(owner, "50.0000", "0.0000");
        assertLedgerTotal(owner, 0);
        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", runId)
                        .with(auth("mgt-subject", EXECUTE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(runUpdatedAt(runId)).isEqualTo(cancelledUpdatedAt);
        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(recordingProvider.callsFor(model.modelCode())).isEmpty();
        assertAccount(owner, "50.0000", "0.0000");
        assertLedgerTotal(owner, 0);
    }

    @Test
    void cancelRunningRunRefundsOnceAndIgnoresLateStepCompletion() throws Exception {
        TestActor manager = createActor("skill-v2-cancel-running-manager", MANAGE);
        TestActor actor = createActor("skill-v2-cancel-running", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(BLOCKING_PROTOCOL, "25.0000");
        VersionDefinition version = createVersion(
                manager.caller(), "{\"steps\":[\"First step\",\"Second step\"]}");
        long runId;
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            blockingProvider.arm(2);
            Future<SkillRunView> future = executor.submit(() -> skillExecutionService.complete(
                    version.id(),
                    model.modelCode(),
                    "Cancel this run",
                    "cancel-running-" + uniqueSuffix(),
                    List.of(),
                    principal(actor)));
            assertThat(blockingProvider.awaitEntered()).isTrue();
            runId = latestRunId(version.id());
            assertThat(runState(runId)).isEqualTo("RUNNING/FROZEN");
            assertThat(count(
                    "select count(*) from rh_skill_run_step where run_id = ? and step_no = 1 and status = 'SUCCEEDED'",
                    runId)).isEqualTo(1);
            assertThat(count("select count(*) from rh_skill_run_step where run_id = ?", runId)).isEqualTo(1);
            assertThat(recordingProvider.callsFor(model.modelCode())).isEmpty();

            mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", runId).with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value((int) runId))
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                    .andExpect(jsonPath("$.errorCode").value("SKILL_RUN_CANCELLED"))
                    .andExpect(jsonPath("$.errorMessage").value(CANCELLED_MESSAGE))
                    .andExpect(jsonPath("$.output").doesNotExist());
            OffsetDateTime cancelledUpdatedAt = runUpdatedAt(runId);
            assertThat(runState(runId)).isEqualTo("CANCELLED/REFUNDED");
            assertThat(count("select count(*) from rh_skill_run_step where run_id = ?", runId)).isEqualTo(1);
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
            assertLedgerTotal(actor, 2);

            mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", runId).with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
            assertThat(runUpdatedAt(runId)).isEqualTo(cancelledUpdatedAt);
            assertAccount(actor, "100.0000", "0.0000");
            assertLedgerTotal(actor, 2);

            blockingProvider.release();
            SkillRunView late = future.get(10, TimeUnit.SECONDS);
            assertThat(late.id()).isEqualTo(runId);
            assertThat(late.status()).isEqualTo("CANCELLED");
            assertThat(late.billingStatus()).isEqualTo("REFUNDED");
            assertThat(late.errorCode()).isEqualTo("SKILL_RUN_CANCELLED");
            assertThat(late.output()).isNull();
            assertThat(late.steps()).hasSize(1);
            assertThat(runState(runId)).isEqualTo("CANCELLED/REFUNDED");
            assertThat(jdbcTemplate.queryForObject(
                    "select output_text from rh_skill_run where id = ?", String.class, runId)).isNull();
            assertThat(count("select count(*) from rh_skill_run_step where run_id = ?", runId)).isEqualTo(1);
            assertAccount(actor, "100.0000", "0.0000");
            assertLedger(actor, runId, "25.0000", "REFUND", "FREEZE");
            assertLedgerTotal(actor, 2);
        } finally {
            blockingProvider.release();
            executor.shutdownNow();
        }
    }

    @Test
    void cancelTerminalRunLeavesOutcomeUnchanged() throws Exception {
        TestActor manager = createActor("skill-v2-cancel-terminal-manager", MANAGE);
        TestActor actor = createActor("skill-v2-cancel-terminal", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "10.0000");
        VersionDefinition version = createVersion(manager.caller(), "{\"instructions\":\"Terminal cancel\"}");
        MvcResult succeeded = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(model.modelCode(), "Done run", "terminal-done-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andReturn();
        String succeededBody = succeeded.getResponse().getContentAsString();
        long succeededRunId = readLong(succeededBody, "$.id");
        String succeededOutput = (String) JsonPath.read(succeededBody, "$.output");
        OffsetDateTime succeededUpdatedAt = runUpdatedAt(succeededRunId);
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, succeededRunId, "10.0000", "SETTLE", "FREEZE");

        TestActor other = createActor("skill-v2-cancel-terminal-other", READ, EXECUTE);
        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", succeededRunId).with(other.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SKILL_RUN_ACCESS_DENIED"));
        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", succeededRunId)
                        .with(auth("mgt-subject", EXECUTE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.output").value(succeededOutput));
        assertThat(runUpdatedAt(succeededRunId)).isEqualTo(succeededUpdatedAt);
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, succeededRunId, "10.0000", "SETTLE", "FREEZE");

        ModelDefinition failingModel = createModel(FAILING_PROTOCOL, "5.0000");
        failingProvider.configure(0);
        MvcResult failed = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(failingModel.modelCode(), "Fail run", "terminal-fail-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("PROVIDER_REQUEST_FAILED"))
                .andReturn();
        long failedRunId = readLong(failed.getResponse().getContentAsString(), "$.id");
        OffsetDateTime failedUpdatedAt = runUpdatedAt(failedRunId);
        mockMvc.perform(post(API_PATH + "/skill-runs/{runId}/cancel", failedRunId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.errorCode").value("PROVIDER_REQUEST_FAILED"));
        assertThat(runUpdatedAt(failedRunId)).isEqualTo(failedUpdatedAt);
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, failedRunId, "5.0000", "REFUND", "FREEZE");
        assertLedgerTotal(actor, 4);
    }

    @Test
    void timeoutRecoveryRefundsStuckRunOnceAndSkipsWaitingAndTerminalRuns() throws Exception {
        TestActor manager = createActor("skill-v2-timeout-manager", MANAGE);
        TestActor actor = createActor("skill-v2-timeout", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        ModelDefinition recordModel = createModel(RECORDING_PROTOCOL, "10.0000");
        ModelDefinition blockingModel = createModel(BLOCKING_PROTOCOL, "20.0000");
        VersionDefinition waitingVersion = createVersion(
                manager.caller(),
                "{\"requiredInputs\":[{\"name\":\"topic\",\"required\":true}]}");
        VersionDefinition simpleVersion = createVersion(manager.caller(), "{\"instructions\":\"Simple\"}");
        MvcResult waiting = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", waitingVersion.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(recordModel.modelCode(), "Waiting run", "timeout-wait-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITING_INPUT"))
                .andReturn();
        long waitingRunId = readLong(waiting.getResponse().getContentAsString(), "$.id");
        MvcResult succeeded = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", simpleVersion.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(recordModel.modelCode(), "Done run", "timeout-done-" + uniqueSuffix())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andReturn();
        long succeededRunId = readLong(succeeded.getResponse().getContentAsString(), "$.id");
        assertAccount(actor, "90.0000", "0.0000");
        assertLedger(actor, succeededRunId, "10.0000", "SETTLE", "FREEZE");

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            blockingProvider.arm(1);
            Future<SkillRunView> future = executor.submit(() -> skillExecutionService.complete(
                    simpleVersion.id(),
                    blockingModel.modelCode(),
                    "Stuck run",
                    "timeout-stuck-" + uniqueSuffix(),
                    List.of(),
                    principal(actor)));
            assertThat(blockingProvider.awaitEntered()).isTrue();
            long stuckRunId = latestRunId(simpleVersion.id());
            assertThat(runState(stuckRunId)).isEqualTo("RUNNING/FROZEN");
            assertAccount(actor, "70.0000", "20.0000");
            assertLedger(actor, stuckRunId, "20.0000", "FREEZE");
            assertThat(recoveryService.recoverRun(stuckRunId)).isFalse();
            recoveryService.recoverStuckRuns();
            assertThat(runState(stuckRunId)).isEqualTo("RUNNING/FROZEN");
            assertThat(runErrorCode(stuckRunId)).isNull();
            assertAccount(actor, "70.0000", "20.0000");

            Instant stale = Instant.now().minusSeconds(3600);
            backdateRun(waitingRunId, stale);
            backdateRun(succeededRunId, stale);
            OffsetDateTime waitingUpdatedAt = runUpdatedAt(waitingRunId);
            OffsetDateTime succeededUpdatedAt = runUpdatedAt(succeededRunId);
            backdateRun(stuckRunId, stale);
            int recovered = recoveryService.recoverStuckRuns();
            assertThat(recovered).isGreaterThanOrEqualTo(1);

            mockMvc.perform(get(API_PATH + "/skill-runs/{runId}", stuckRunId).with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("FAILED"))
                    .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                    .andExpect(jsonPath("$.errorCode").value("SKILL_RUN_TIMEOUT"))
                    .andExpect(jsonPath("$.errorMessage").value(TIMEOUT_MESSAGE))
                    .andExpect(jsonPath("$.output").doesNotExist());
            assertThat(runState(stuckRunId)).isEqualTo("FAILED/REFUNDED");
            assertThat(runState(waitingRunId)).isEqualTo("WAITING_INPUT/UNBILLED");
            assertThat(runUpdatedAt(waitingRunId)).isEqualTo(waitingUpdatedAt);
            assertThat(runState(succeededRunId)).isEqualTo("SUCCEEDED/SETTLED");
            assertThat(runUpdatedAt(succeededRunId)).isEqualTo(succeededUpdatedAt);
            assertAccount(actor, "90.0000", "0.0000");
            assertLedger(actor, stuckRunId, "20.0000", "REFUND", "FREEZE");
            assertLedger(actor, succeededRunId, "10.0000", "SETTLE", "FREEZE");
            assertLedgerTotal(actor, 4);
            OffsetDateTime recoveredUpdatedAt = runUpdatedAt(stuckRunId);
            assertThat(recoveryService.recoverRun(stuckRunId)).isFalse();
            recoveryService.recoverStuckRuns();
            assertThat(runState(stuckRunId)).isEqualTo("FAILED/REFUNDED");
            assertThat(runUpdatedAt(stuckRunId)).isEqualTo(recoveredUpdatedAt);
            assertThat(runErrorCode(stuckRunId)).isEqualTo("SKILL_RUN_TIMEOUT");
            assertAccount(actor, "90.0000", "0.0000");
            assertLedgerTotal(actor, 4);

            blockingProvider.release();
            SkillRunView late = future.get(10, TimeUnit.SECONDS);
            assertThat(late.id()).isEqualTo(stuckRunId);
            assertThat(late.status()).isEqualTo("FAILED");
            assertThat(late.billingStatus()).isEqualTo("REFUNDED");
            assertThat(late.errorCode()).isEqualTo("SKILL_RUN_TIMEOUT");
            assertThat(late.output()).isNull();
            assertThat(runState(stuckRunId)).isEqualTo("FAILED/REFUNDED");
            assertThat(jdbcTemplate.queryForObject(
                    "select output_text from rh_skill_run where id = ?", String.class, stuckRunId)).isNull();
            assertThat(count("select count(*) from rh_skill_run_step where run_id = ?", stuckRunId)).isZero();
            assertAccount(actor, "90.0000", "0.0000");
            assertLedger(actor, stuckRunId, "20.0000", "REFUND", "FREEZE");
            assertLedgerTotal(actor, 4);
        } finally {
            blockingProvider.release();
            executor.shutdownNow();
        }
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + uniqueSuffix();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(subject, userId, caller);
    }

    private LocalPrincipal principal(TestActor actor) {
        return new LocalPrincipal(
                actor.userId(),
                TestAuth.ISSUER,
                actor.subject(),
                actor.subject(),
                null,
                Set.of("USER"),
                Set.of("skill:execute", "skill:read"));
    }

    private VersionDefinition createVersion(RequestPostProcessor manager, String manifestJson) throws Exception {
        String code = "skill-v2-" + uniqueSuffix();
        Map<String, Object> skillBody = new LinkedHashMap<>();
        skillBody.put("code", code);
        skillBody.put("name", "Runtime v2 skill");
        skillBody.put("description", "Skill used by runtime v2 tests");
        MvcResult skill = mockMvc.perform(post(API_PATH + "/skills")
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skillBody)))
                .andExpect(status().isCreated())
                .andReturn();
        long skillId = readLong(skill.getResponse().getContentAsString(), "$.id");
        Map<String, Object> versionBody = new LinkedHashMap<>();
        versionBody.put("version", "1.0.0");
        versionBody.put("manifestJson", manifestJson);
        versionBody.put("packageDigest", uniqueDigest());
        MvcResult published = mockMvc.perform(post(API_PATH + "/skills/{skillId}/versions", skillId)
                        .with(manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(versionBody)))
                .andExpect(status().isCreated())
                .andReturn();
        long versionId = readLong(published.getResponse().getContentAsString(), "$.versions[0].id");
        return new VersionDefinition(skillId, versionId);
    }

    private MvcResult addResource(
            RequestPostProcessor caller,
            long versionId,
            String path,
            String contentType,
            String content) throws Exception {
        return mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/resources", versionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resourceBody(path, contentType, content)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private String resourceBody(String path, String contentType, String content) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("path", path);
        body.put("contentType", contentType);
        body.put("content", content);
        return objectMapper.writeValueAsString(body);
    }

    private String runBody(String modelCode, String input, String clientRequestId) throws Exception {
        return runBody(modelCode, input, clientRequestId, null);
    }

    private String runBody(
            String modelCode,
            String input,
            String clientRequestId,
            List<Map<String, String>> inputValues) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("modelCode", modelCode);
        body.put("input", input);
        body.put("clientRequestId", clientRequestId);
        if (inputValues != null) {
            body.put("inputValues", inputValues);
        }
        return objectMapper.writeValueAsString(body);
    }

    private String provideBody(List<Map<String, String>> values) throws Exception {
        return objectMapper.writeValueAsString(Map.of("values", values));
    }

    private static Map<String, String> inputValue(String name, String value) {
        Map<String, String> inputValue = new LinkedHashMap<>();
        inputValue.put("name", name);
        inputValue.put("value", value);
        return inputValue;
    }

    private void assertValidation(
            MockHttpServletRequestBuilder request, RequestPostProcessor caller, String body, String expectedField)
            throws Exception {
        MvcResult result = mockMvc.perform(request.with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andReturn();
        List<String> fields = JsonPath.read(
                result.getResponse().getContentAsString(), "$.fieldErrors[*].field");
        assertThat(fields).contains(expectedField);
    }

    private void expectForbidden(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    private ModelDefinition createModel(String protocol, String unitCost) {
        Instant now = Instant.now();
        String suffix = uniqueSuffix();
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Runtime v2 test provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Runtime v2 test model",
                "TEXT",
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private void fundAccount(TestActor actor, String amount) throws Exception {
        mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller()))
                .andExpect(status().isOk());
        int updated = jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal(amount),
                actor.userId());
        assertThat(updated).isEqualTo(1);
    }

    private void assertAccount(TestActor actor, String available, String frozen) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertThat(readDecimal(body, "$.availableBalance")).isEqualByComparingTo(available);
        assertThat(readDecimal(body, "$.frozenBalance")).isEqualByComparingTo(frozen);
    }

    private void assertLedger(
            TestActor actor, long runId, String expectedAmount, String... expectedChangeTypes) throws Exception {
        MvcResult result = mockMvc.perform(get(API_PATH + "/billing/ledger?page=0&size=100").with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        List<String> changeTypes = JsonPath.read(body, "$.items[*].changeType");
        List<Number> bizIds = JsonPath.read(body, "$.items[*].bizId");
        List<String> matching = new java.util.ArrayList<>();
        for (int index = 0; index < changeTypes.size(); index++) {
            if (bizIds.get(index).longValue() != runId) {
                continue;
            }
            assertThat(JsonPath.read(body, "$.items[" + index + "].bizType").toString()).isEqualTo("SKILL_RUN");
            assertThat(readDecimal(body, "$.items[" + index + "].amount")).isEqualByComparingTo(expectedAmount);
            matching.add(changeTypes.get(index));
        }
        assertThat(matching).containsExactly(expectedChangeTypes);
    }

    private void assertLedgerTotal(TestActor actor, int expected) throws Exception {
        mockMvc.perform(get(API_PATH + "/billing/ledger").param("page", "0").param("size", "100").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(expected));
    }

    private long latestRunId(long versionId) {
        Long runId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_skill_run where skill_version_id = ?",
                Long.class,
                versionId);
        assertThat(runId).isNotNull();
        return runId;
    }

    private String runState(long runId) {
        return jdbcTemplate.queryForObject(
                "select concat(status, '/', billing_status) from rh_skill_run where id = ?",
                String.class,
                runId);
    }

    private String runErrorCode(long runId) {
        return jdbcTemplate.queryForObject(
                "select error_code from rh_skill_run where id = ?", String.class, runId);
    }

    private OffsetDateTime runUpdatedAt(long runId) {
        return jdbcTemplate.queryForObject(
                "select updated_at from rh_skill_run where id = ?", OffsetDateTime.class, runId);
    }

    private void backdateRun(long runId, Instant updatedAt) {
        int updated = jdbcTemplate.update(
                "update rh_skill_run set updated_at = ? where id = ?",
                OffsetDateTime.ofInstant(updatedAt, ZoneOffset.UTC),
                runId);
        assertThat(updated).isEqualTo(1);
    }

    private int count(String sql, Object... args) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, args);
        assertThat(count).isNotNull();
        return count;
    }

    private static String sha256Hex(String content) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(content.getBytes(StandardCharsets.UTF_8)));
    }

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String uniqueDigest() {
        return uniqueSuffix() + uniqueSuffix();
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private static BigDecimal readDecimal(String body, String path) {
        Object value = JsonPath.read(body, path);
        return new BigDecimal(value.toString());
    }

    private record TestActor(String subject, long userId, RequestPostProcessor caller) {
    }

    private record ModelDefinition(String modelCode) {
    }

    private record VersionDefinition(long skillId, long versionId) {
        long id() {
            return versionId;
        }
    }

    private record RecordedCall(TextProviderRequest request, String response, boolean transactionActive) {
    }

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        RecordingV2TextProviderClient skillV2RecordingTextProviderClient() {
            return new RecordingV2TextProviderClient();
        }

        @Bean
        FailingAfterV2TextProviderClient skillV2FailingAfterTextProviderClient() {
            return new FailingAfterV2TextProviderClient();
        }

        @Bean
        BlockingV2TextProviderClient skillV2BlockingTextProviderClient() {
            return new BlockingV2TextProviderClient();
        }
    }

    static final class RecordingV2TextProviderClient implements TextProviderClient {
        private final List<RecordedCall> calls = new CopyOnWriteArrayList<>();

        @Override
        public String protocol() {
            return RECORDING_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            String response = "Echo " + request.messages().getLast().content();
            calls.add(new RecordedCall(request, response, TransactionSynchronizationManager.isActualTransactionActive()));
            return new TextProviderResult(response);
        }

        List<RecordedCall> callsFor(String modelCode) {
            return calls.stream()
                    .filter(call -> call.request().modelCode().equals(modelCode))
                    .toList();
        }
    }

    static final class FailingAfterV2TextProviderClient implements TextProviderClient {
        private final AtomicInteger callCount = new AtomicInteger();
        private volatile int allowedSuccessfulCalls;

        void configure(int allowed) {
            allowedSuccessfulCalls = allowed;
            callCount.set(0);
        }

        int callCount() {
            return callCount.get();
        }

        @Override
        public String protocol() {
            return FAILING_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            int call = callCount.incrementAndGet();
            if (call > allowedSuccessfulCalls) {
                throw new TextProviderException("PROVIDER_REQUEST_FAILED", "Text provider request failed (HTTP 503).");
            }
            return new TextProviderResult("Step output " + call);
        }
    }

    static final class BlockingV2TextProviderClient implements TextProviderClient {
        private volatile CountDownLatch entered = new CountDownLatch(1);
        private volatile CountDownLatch release = new CountDownLatch(1);
        private final AtomicInteger callCount = new AtomicInteger();
        private volatile int blockedCall = 1;

        void arm(int callNumber) {
            blockedCall = callNumber;
            callCount.set(0);
            entered = new CountDownLatch(1);
            release = new CountDownLatch(1);
        }

        boolean awaitEntered() throws InterruptedException {
            return entered.await(5, TimeUnit.SECONDS);
        }

        void release() {
            release.countDown();
        }

        @Override
        public String protocol() {
            return BLOCKING_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            int call = callCount.incrementAndGet();
            if (call == blockedCall) {
                entered.countDown();
                try {
                    if (!release.await(15, TimeUnit.SECONDS)) {
                        throw new TextProviderException(
                                "TEST_SKILL_BLOCK_TIMEOUT", "Blocking text provider was not released.");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new TextProviderException(
                            "TEST_SKILL_INTERRUPTED", "Blocking text provider was interrupted.", exception);
                }
            }
            return new TextProviderResult("Late " + request.messages().getLast().content());
        }
    }
}

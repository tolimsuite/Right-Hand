package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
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
@Import(SkillExecutionIntegrationTest.TestTextProviderConfiguration.class)
class SkillExecutionIntegrationTest {
    private static final String READ = "skill:read";
    private static final String EXECUTE = "skill:execute";
    private static final String MANAGE = "skill:manage";
    private static final String BILLING_READ = "billing:read";
    private static final String RECORDING_PROTOCOL = "test-skill-text";
    private static final String FAILING_PROTOCOL = "test-skill-text-fail";
    private static final String EMPTY_PROTOCOL = "test-skill-text-empty";
    private static final String OVERSIZED_PROTOCOL = "test-skill-text-oversized";
    private static final String SHORT_PROTOCOL = "test-skill-text-short";
    private static final String DEFAULT_SYSTEM_PROMPT =
            "You are executing a published skill. Respond to the user's input and return only the result.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RecordingTextProviderClient recordingTextProviderClient;

    @Autowired
    private FailingTextProviderClient failingTextProviderClient;

    @Test
    void runSucceedsSendsInstructionsAndSettlesFixedCost() throws Exception {
        TestActor actor = createActor("skill-run-success", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "25.0000");
        VersionDefinition version = createVersion(
                auth("skill-run-success-manager-" + uniqueSuffix(), MANAGE),
                "{\"instructions\":\"You are a meticulous editor.\"}");
        String clientRequestId = "run-" + uniqueSuffix();
        String input = "Rewrite this sentence";

        MvcResult created = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(model.modelCode(), input, clientRequestId)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.skillId").value((int) version.skillId()))
                .andExpect(jsonPath("$.skillVersionId").value((int) version.id()))
                .andExpect(jsonPath("$.ownerUserId").value((int) actor.userId()))
                .andExpect(jsonPath("$.modelCode").value(model.modelCode()))
                .andExpect(jsonPath("$.clientRequestId").value(clientRequestId))
                .andExpect(jsonPath("$.input").value(input))
                .andExpect(jsonPath("$.output").value("Echo " + input))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        String createdBody = created.getResponse().getContentAsString();
        long runId = readLong(createdBody, "$.id");
        assertThat(URI.create(created.getResponse().getHeader("Location")).getPath())
                .isEqualTo(API_PATH + "/skill-runs/" + runId);
        assertThat(readDecimal(createdBody, "$.unitCost")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(createdBody, "$.actualCost")).isEqualByComparingTo("25.0000");
        assertThat((Object) JsonPath.read(createdBody, "$.errorCode")).isNull();
        assertThat((Object) JsonPath.read(createdBody, "$.errorMessage")).isNull();

        List<RecordedCall> calls = recordingTextProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(1);
        RecordedCall call = calls.getFirst();
        assertThat(call.transactionActive()).isFalse();
        assertThat(call.runStateAtCall()).isEqualTo("RUNNING/FROZEN");
        assertThat(call.request().modelCode()).isEqualTo(model.modelCode());
        assertThat(call.request().baseUrl()).isEqualTo("http://provider.invalid");
        assertThat(call.request().providerCode()).startsWith("provider-");
        assertThat(call.request().messages()).containsExactly(
                new TextProviderMessage("system", "You are a meticulous editor."),
                new TextProviderMessage("user", input));

        mockMvc.perform(get(API_PATH + "/skill-runs/{runId}", runId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.output").value("Echo " + input))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.billingStatus").value("SETTLED"));

        assertAccount(actor, "75.0000", "0.0000");
        MvcResult ledger = mockMvc.perform(get(API_PATH + "/billing/ledger")
                        .param("page", "0")
                        .param("size", "20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("SETTLE"))
                .andExpect(jsonPath("$.items[0].bizType").value("SKILL_RUN"))
                .andExpect(jsonPath("$.items[0].bizId").value((int) runId))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"))
                .andExpect(jsonPath("$.items[1].bizType").value("SKILL_RUN"))
                .andExpect(jsonPath("$.items[1].bizId").value((int) runId))
                .andReturn();
        String ledgerBody = ledger.getResponse().getContentAsString();
        assertThat(readDecimal(ledgerBody, "$.items[0].amount")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(ledgerBody, "$.items[0].frozenAfter")).isEqualByComparingTo("0.0000");
        assertThat(readDecimal(ledgerBody, "$.items[1].amount")).isEqualByComparingTo("25.0000");
        assertThat(readDecimal(ledgerBody, "$.items[1].frozenAfter")).isEqualByComparingTo("25.0000");
        assertThat(jdbcTemplate.queryForObject(
                "select concat(status, '/', billing_status) from rh_skill_run where id = ?",
                String.class,
                runId)).isEqualTo("SUCCEEDED/SETTLED");
        assertThat(jdbcTemplate.queryForObject(
                "select output_text from rh_skill_run where id = ?", String.class, runId))
                .isEqualTo("Echo " + input);
        assertThat(count("select count(*) from rh_skill_run where skill_version_id = ?", version.id())).isEqualTo(1);
    }

    @Test
    void manifestPromptPrefersInstructionsSupportsLegacyFieldAndFallsBackToDefault() throws Exception {
        TestActor actor = createActor("skill-run-prompt", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "1.0000");
        RequestPostProcessor manager = auth("skill-run-prompt-manager-" + uniqueSuffix(), MANAGE);
        VersionDefinition legacy = createVersion(manager, "{\"systemPrompt\":\"Legacy prompt\"}");
        VersionDefinition preferred = createVersion(
                manager, "{\"instructions\":\"Preferred prompt\",\"systemPrompt\":\"Ignored prompt\"}");
        VersionDefinition defaulted = createVersion(manager, "{\"name\":\"no prompt\"}");

        createRunId(actor, legacy, model.modelCode(), "legacy input", "legacy-" + uniqueSuffix());
        createRunId(actor, preferred, model.modelCode(), "preferred input", "preferred-" + uniqueSuffix());
        createRunId(actor, defaulted, model.modelCode(), "default input", "default-" + uniqueSuffix());

        List<RecordedCall> calls = recordingTextProviderClient.callsFor(model.modelCode());
        assertThat(calls).hasSize(3);
        assertThat(calls.get(0).request().messages()).containsExactly(
                new TextProviderMessage("system", "Legacy prompt"),
                new TextProviderMessage("user", "legacy input"));
        assertThat(calls.get(1).request().messages()).containsExactly(
                new TextProviderMessage("system", "Preferred prompt"),
                new TextProviderMessage("user", "preferred input"));
        assertThat(calls.get(2).request().messages()).containsExactly(
                new TextProviderMessage("system", DEFAULT_SYSTEM_PROMPT),
                new TextProviderMessage("user", "default input"));
        assertAccount(actor, "97.0000", "0.0000");
    }

    @Test
    void providerFailureMarksRunFailedRefundsHoldAndLeavesNoOutput() throws Exception {
        TestActor actor = createActor("skill-run-failure", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "40.0000");
        ModelDefinition model = createModel(FAILING_PROTOCOL, "10.0000");
        VersionDefinition version = createVersion(
                auth("skill-run-failure-manager-" + uniqueSuffix(), MANAGE),
                "{\"instructions\":\"Fail this run\"}");
        int callsBefore = failingTextProviderClient.callCount();

        MvcResult failed = createRun(
                actor.caller(),
                version.id(),
                runBody(model.modelCode(), "Will fail", "fail-" + uniqueSuffix()));
        String failedBody = failed.getResponse().getContentAsString();
        long runId = readLong(failedBody, "$.id");
        assertThat(failed.getResponse().getHeader("Location"))
                .endsWith(API_PATH + "/skill-runs/" + runId);
        assertThat(failedBody)
                .contains("\"status\":\"FAILED\"")
                .contains("\"billingStatus\":\"REFUNDED\"");
        assertThat((Object) JsonPath.read(failedBody, "$.output")).isNull();
        assertThat((Object) JsonPath.read(failedBody, "$.errorCode")).isEqualTo("PROVIDER_REQUEST_FAILED");
        assertThat((Object) JsonPath.read(failedBody, "$.errorMessage"))
                .isEqualTo("Text provider request failed (HTTP 503).");
        assertThat(readDecimal(failedBody, "$.actualCost")).isEqualByComparingTo("0.0000");
        assertThat(readDecimal(failedBody, "$.unitCost")).isEqualByComparingTo("10.0000");
        assertThat(failingTextProviderClient.callCount()).isEqualTo(callsBefore + 1);

        assertAccount(actor, "40.0000", "0.0000");
        MvcResult ledger = mockMvc.perform(get(API_PATH + "/billing/ledger")
                        .param("page", "0")
                        .param("size", "20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].changeType").value("REFUND"))
                .andExpect(jsonPath("$.items[0].bizType").value("SKILL_RUN"))
                .andExpect(jsonPath("$.items[0].bizId").value((int) runId))
                .andExpect(jsonPath("$.items[1].changeType").value("FREEZE"))
                .andExpect(jsonPath("$.items[1].bizType").value("SKILL_RUN"))
                .andExpect(jsonPath("$.items[1].bizId").value((int) runId))
                .andReturn();
        assertThat(readDecimal(ledger.getResponse().getContentAsString(), "$.items[0].amount"))
                .isEqualByComparingTo("10.0000");
        assertThat(jdbcTemplate.queryForObject(
                "select output_text from rh_skill_run where id = ?", String.class, runId)).isNull();
        assertThat(jdbcTemplate.queryForObject(
                "select concat(status, '/', billing_status) from rh_skill_run where id = ?",
                String.class,
                runId)).isEqualTo("FAILED/REFUNDED");
        mockMvc.perform(get(API_PATH + "/skill-runs/{runId}", runId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.billingStatus").value("REFUNDED"))
                .andExpect(jsonPath("$.output").doesNotExist());
    }

    @Test
    void invalidProviderResponsesFailSafelyAndRefund() throws Exception {
        TestActor actor = createActor("skill-run-invalid-response", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "30.0000");
        ModelDefinition emptyModel = createModel(EMPTY_PROTOCOL, "5.0000");
        ModelDefinition oversizedModel = createModel(OVERSIZED_PROTOCOL, "5.0000");
        VersionDefinition version = createVersion(
                auth("skill-run-invalid-response-manager-" + uniqueSuffix(), MANAGE),
                "{\"instructions\":\"Check the response\"}");

        MvcResult empty = createRun(
                actor.caller(),
                version.id(),
                runBody(emptyModel.modelCode(), "empty response", "empty-" + uniqueSuffix()));
        String emptyBody = empty.getResponse().getContentAsString();
        long emptyRunId = readLong(emptyBody, "$.id");
        assertThat(emptyBody)
                .contains("\"status\":\"FAILED\"")
                .contains("\"billingStatus\":\"REFUNDED\"");
        assertThat((Object) JsonPath.read(emptyBody, "$.errorCode")).isEqualTo("PROVIDER_EMPTY_RESULT");
        assertThat((Object) JsonPath.read(emptyBody, "$.errorMessage"))
                .isEqualTo("Text provider returned no content.");
        assertThat((Object) JsonPath.read(emptyBody, "$.output")).isNull();

        MvcResult oversized = createRun(
                actor.caller(),
                version.id(),
                runBody(oversizedModel.modelCode(), "oversized response", "long-" + uniqueSuffix()));
        String oversizedBody = oversized.getResponse().getContentAsString();
        long oversizedRunId = readLong(oversizedBody, "$.id");
        assertThat(oversizedBody)
                .contains("\"status\":\"FAILED\"")
                .contains("\"billingStatus\":\"REFUNDED\"");
        assertThat((Object) JsonPath.read(oversizedBody, "$.errorCode"))
                .isEqualTo("PROVIDER_RESPONSE_TOO_LONG");
        assertThat((Object) JsonPath.read(oversizedBody, "$.errorMessage"))
                .isEqualTo("Text provider response exceeds the allowed length.");
        assertThat((Object) JsonPath.read(oversizedBody, "$.output")).isNull();

        assertAccount(actor, "30.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger")
                        .param("page", "0")
                        .param("size", "20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items[0].changeType").value("REFUND"))
                .andExpect(jsonPath("$.items[0].bizId").value((int) oversizedRunId))
                .andExpect(jsonPath("$.items[2].changeType").value("REFUND"))
                .andExpect(jsonPath("$.items[2].bizId").value((int) emptyRunId));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_skill_run where skill_version_id = ? and output_text is not null",
                Integer.class,
                version.id())).isZero();
    }

    @Test
    void replayReturnsOriginalRunWithoutDuplicateProviderCallOrCharge() throws Exception {
        TestActor actor = createActor("skill-run-replay", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "25.0000");
        ModelDefinition otherModel = createModel(RECORDING_PROTOCOL, "5.0000");
        RequestPostProcessor manager = auth("skill-run-replay-manager-" + uniqueSuffix(), MANAGE);
        VersionDefinition version = createVersion(manager, "{\"instructions\":\"Replay me\"}");
        VersionDefinition otherVersion = createVersion(manager, "{\"instructions\":\"Other version\"}");
        String clientRequestId = "replay-" + uniqueSuffix();
        String body = runBody(model.modelCode(), "Repeatable skill input", clientRequestId);

        MvcResult first = createRun(actor.caller(), version.id(), body);
        String firstBody = first.getResponse().getContentAsString();
        long runId = readLong(firstBody, "$.id");
        String location = first.getResponse().getHeader("Location");
        MvcResult replay = mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", location))
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andReturn();
        assertThat(replay.getResponse().getContentAsString()).isEqualTo(firstBody);
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger").param("page", "0").param("size", "20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        assertThat(count(
                "select count(*) from rh_skill_run where owner_user_id = ? and client_request_id = ?",
                actor.userId(),
                clientRequestId)).isEqualTo(1);

        assertIdempotencyConflict(actor.caller(), version.id(),
                runBody(model.modelCode(), "Different input", clientRequestId));
        assertIdempotencyConflict(actor.caller(), version.id(),
                runBody(otherModel.modelCode(), "Repeatable skill input", clientRequestId));
        assertIdempotencyConflict(actor.caller(), otherVersion.id(), body);
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertThat(recordingTextProviderClient.callsFor(otherModel.modelCode())).isEmpty();
        assertAccount(actor, "75.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger").param("page", "0").param("size", "20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        TestActor otherOwner = createActor("skill-run-replay-other", READ, EXECUTE, BILLING_READ);
        fundAccount(otherOwner, "100.0000");
        MvcResult otherCreated = createRun(otherOwner.caller(), version.id(), body);
        long otherRunId = readLong(otherCreated.getResponse().getContentAsString(), "$.id");
        assertThat(otherRunId).isNotEqualTo(runId);
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(2);
        assertAccount(otherOwner, "75.0000", "0.0000");
    }

    @Test
    void endpointsEnforceAuthoritiesOwnershipAndMgtAccess() throws Exception {
        VersionDefinition version = createVersion(
                auth("skill-access-manager-" + uniqueSuffix(), MANAGE),
                "{\"instructions\":\"Access check\"}");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "1.0000");
        String body = runBody(model.modelCode(), "Access check input", "access-" + uniqueSuffix());

        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get(API_PATH + "/skill-runs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        TestActor readerOnly = createActor("skill-access-reader", READ);
        expectForbidden(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                .with(readerOnly.caller())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));

        TestActor nobody = createActor("skill-access-nobody");
        expectForbidden(get(API_PATH + "/skill-runs").with(nobody.caller()));
        expectForbidden(get(API_PATH + "/skill-runs/{runId}", 1L).with(nobody.caller()));

        TestActor executorOnly = createActor("skill-access-executor", EXECUTE, BILLING_READ);
        fundAccount(executorOnly, "10.0000");
        MvcResult created = createRun(executorOnly.caller(), version.id(), body);
        long runId = readLong(created.getResponse().getContentAsString(), "$.id");
        expectForbidden(get(API_PATH + "/skill-runs/{runId}", runId).with(executorOnly.caller()));

        mockMvc.perform(get(API_PATH + "/skill-runs/{runId}", runId).with(readerOnly.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SKILL_RUN_ACCESS_DENIED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get(API_PATH + "/skill-runs").with(readerOnly.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get(API_PATH + "/skill-runs/{runId}", 9_000_000_000L).with(readerOnly.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_RUN_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());

        mockMvc.perform(get(API_PATH + "/skill-runs/{runId}", runId).with(auth("mgt-subject", READ)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) runId))
                .andExpect(jsonPath("$.ownerUserId").value((int) executorOnly.userId()))
                .andExpect(jsonPath("$.output").value("Echo Access check input"));
    }

    @Test
    void missingVersionReturnsNotFoundWithoutCallingProvider() throws Exception {
        TestActor actor = createActor("skill-missing-version", EXECUTE);
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "1.0000");
        long missingVersionId = jdbcTemplate.queryForObject(
                "select coalesce(max(id), 0) from rh_skill_version", Long.class) + 100000L;

        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", missingVersionId)
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(model.modelCode(), "No version", "missing-version-" + uniqueSuffix())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKILL_VERSION_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).isEmpty();
        assertThat(count("select count(*) from rh_skill_run where skill_version_id = ?", missingVersionId)).isZero();
    }

    @Test
    void invalidAndNonObjectManifestsAreRejectedBeforeBillingOrProviderCall() throws Exception {
        TestActor actor = createActor("skill-manifest", EXECUTE, BILLING_READ);
        fundAccount(actor, "50.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "1.0000");
        RequestPostProcessor manager = auth("skill-manifest-manager-" + uniqueSuffix(), MANAGE);
        String[] invalidManifests = {
                "[]",
                "\"text\"",
                "null",
                "123",
                "true",
                "{\"instructions\":123}",
                "{\"systemPrompt\":false}"
        };
        for (int index = 0; index < invalidManifests.length; index++) {
            VersionDefinition version = createVersion(manager, invalidManifests[index]);
            expectInvalidManifest(actor, version, model, "manifest-" + index + "-" + uniqueSuffix());
            assertThat(count("select count(*) from rh_skill_run where skill_version_id = ?", version.id())).isZero();
        }

        VersionDefinition malformed = createVersion(manager, "{}");
        jdbcTemplate.update("update rh_skill_version set manifest_json = ? where id = ?", "not-json", malformed.id());
        expectInvalidManifest(actor, malformed, model, "malformed-" + uniqueSuffix());
        VersionDefinition trailing = createVersion(manager, "{}");
        jdbcTemplate.update(
                "update rh_skill_version set manifest_json = ? where id = ?", "{} trailing", trailing.id());
        expectInvalidManifest(actor, trailing, model, "trailing-" + uniqueSuffix());

        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).isEmpty();
        assertAccount(actor, "50.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger").param("page", "0").param("size", "20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void invalidRunRequestsReturnValidationFailure() throws Exception {
        TestActor actor = createActor("skill-validation", EXECUTE, BILLING_READ);
        fundAccount(actor, "10.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "1.0000");
        VersionDefinition version = createVersion(
                auth("skill-validation-manager-" + uniqueSuffix(), MANAGE),
                "{\"instructions\":\"Validate input\"}");
        String runPath = API_PATH + "/skill-versions/" + version.id() + "/runs";

        assertValidation(post(runPath).with(actor.caller()).contentType(MediaType.APPLICATION_JSON)
                .content(runBody(model.modelCode(), "", "empty-input-" + uniqueSuffix())), "input");
        assertValidation(post(runPath).with(actor.caller()).contentType(MediaType.APPLICATION_JSON)
                .content(runBody(model.modelCode(), "   ", "blank-input-" + uniqueSuffix())), "input");
        assertValidation(post(runPath).with(actor.caller()).contentType(MediaType.APPLICATION_JSON)
                .content(runBody(model.modelCode(), "a".repeat(100001), "long-input-" + uniqueSuffix())), "input");
        assertValidation(post(runPath).with(actor.caller()).contentType(MediaType.APPLICATION_JSON)
                .content(runBody(" ", "valid input", "blank-model-" + uniqueSuffix())), "modelCode");
        assertValidation(post(runPath).with(actor.caller()).contentType(MediaType.APPLICATION_JSON)
                .content(runBody("m".repeat(129), "valid input", "long-model-" + uniqueSuffix())), "modelCode");
        assertValidation(post(runPath).with(actor.caller()).contentType(MediaType.APPLICATION_JSON)
                .content(runBody(model.modelCode(), "valid input", " ")), "clientRequestId");
        assertValidation(post(runPath).with(actor.caller()).contentType(MediaType.APPLICATION_JSON)
                .content(runBody(model.modelCode(), "valid input", "r".repeat(129))), "clientRequestId");
        assertValidation(post(runPath).with(actor.caller()).contentType(MediaType.APPLICATION_JSON)
                .content("{}"), "modelCode", "input", "clientRequestId");

        assertThat(count("select count(*) from rh_skill_run where skill_version_id = ?", version.id())).isZero();
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).isEmpty();
        assertAccount(actor, "10.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger").param("page", "0").param("size", "20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void maximumLengthInputIsAcceptedAndStored() throws Exception {
        TestActor actor = createActor("skill-max-input", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "1.0000");
        ModelDefinition model = createModel(SHORT_PROTOCOL, "1.0000");
        VersionDefinition version = createVersion(
                auth("skill-max-input-manager-" + uniqueSuffix(), MANAGE),
                "{\"instructions\":\"Accept long input\"}");
        String input = "a".repeat(100_000);

        MvcResult created = createRun(
                actor.caller(),
                version.id(),
                runBody(model.modelCode(), input, "max-input-" + uniqueSuffix()));
        String createdBody = created.getResponse().getContentAsString();
        assertThat((Object) JsonPath.read(createdBody, "$.status")).isEqualTo("SUCCEEDED");
        assertThat((Object) JsonPath.read(createdBody, "$.output")).isEqualTo("done");
        assertThat((String) JsonPath.read(createdBody, "$.input")).hasSize(100_000);
        assertAccount(actor, "0.0000", "0.0000");
    }

    @Test
    void insufficientBalanceRollsBackRunAndDoesNotCallProvider() throws Exception {
        TestActor actor = createActor("skill-insufficient", EXECUTE, BILLING_READ);
        fundAccount(actor, "5.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "25.0000");
        VersionDefinition version = createVersion(
                auth("skill-insufficient-manager-" + uniqueSuffix(), MANAGE),
                "{\"instructions\":\"Too expensive\"}");
        String clientRequestId = "expensive-" + uniqueSuffix();
        String body = runBody(model.modelCode(), "Too expensive", clientRequestId);

        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_BALANCE"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        assertThat(count("select count(*) from rh_skill_run where skill_version_id = ?", version.id())).isZero();
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).isEmpty();
        assertAccount(actor, "5.0000", "0.0000");
        mockMvc.perform(get(API_PATH + "/billing/ledger").param("page", "0").param("size", "20")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        fundAccount(actor, "100.0000");
        MvcResult created = createRun(actor.caller(), version.id(), body);
        assertThat((Object) JsonPath.read(created.getResponse().getContentAsString(), "$.status"))
                .isEqualTo("SUCCEEDED");
        assertThat(count("select count(*) from rh_skill_run where skill_version_id = ?", version.id())).isEqualTo(1);
        assertThat(recordingTextProviderClient.callsFor(model.modelCode())).hasSize(1);
        assertAccount(actor, "75.0000", "0.0000");
    }

    @Test
    void listRunsReturnsOnlyOwnRunsNewestFirstWithPagination() throws Exception {
        TestActor actor = createActor("skill-list", READ, EXECUTE, BILLING_READ);
        TestActor other = createActor("skill-list-other", READ, EXECUTE, BILLING_READ);
        fundAccount(actor, "100.0000");
        fundAccount(other, "100.0000");
        ModelDefinition model = createModel(RECORDING_PROTOCOL, "1.0000");
        VersionDefinition version = createVersion(
                auth("skill-list-manager-" + uniqueSuffix(), MANAGE),
                "{\"instructions\":\"List runs\"}");

        long first = createRunId(actor, version, model.modelCode(), "one", "list-one-" + uniqueSuffix());
        long second = createRunId(actor, version, model.modelCode(), "two", "list-two-" + uniqueSuffix());
        long third = createRunId(actor, version, model.modelCode(), "three", "list-three-" + uniqueSuffix());
        long fourth = createRunId(actor, version, model.modelCode(), "four", "list-four-" + uniqueSuffix());
        long otherRun = createRunId(other, version, model.modelCode(), "other", "list-other-" + uniqueSuffix());

        MvcResult pageZero = mockMvc.perform(get(API_PATH + "/skill-runs")
                        .param("page", "0")
                        .param("size", "2")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$.data").doesNotExist())
                .andReturn();
        assertThat(itemIds(pageZero)).containsExactly(fourth, third);

        MvcResult pageOne = mockMvc.perform(get(API_PATH + "/skill-runs")
                        .param("page", "1")
                        .param("size", "2")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn();
        assertThat(itemIds(pageOne)).containsExactly(second, first);

        mockMvc.perform(get(API_PATH + "/skill-runs")
                        .param("page", "2")
                        .param("size", "2")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.total").value(4));
        mockMvc.perform(get(API_PATH + "/skill-runs").param("page", "-1").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
        mockMvc.perform(get(API_PATH + "/skill-runs").param("size", "0").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get(API_PATH + "/skill-runs").param("size", "101").with(actor.caller()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE_SIZE"));

        mockMvc.perform(get(API_PATH + "/skill-runs").with(other.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value((int) otherRun));
    }

    private void expectInvalidManifest(
            TestActor actor, VersionDefinition version, ModelDefinition model, String clientRequestId) throws Exception {
        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", version.id())
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(runBody(model.modelCode(), "Manifest check", clientRequestId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SKILL_MANIFEST"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    private void assertIdempotencyConflict(
            RequestPostProcessor caller, long versionId, String body) throws Exception {
        mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", versionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKILL_RUN_IDEMPOTENCY_CONFLICT"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    private void assertValidation(MockHttpServletRequestBuilder request, String... expectedFields) throws Exception {
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andReturn();
        List<String> fields = JsonPath.read(
                result.getResponse().getContentAsString(), "$.fieldErrors[*].field");
        assertThat(fields).contains(expectedFields);
    }

    private void expectForbidden(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    private MvcResult createRun(RequestPostProcessor caller, long versionId, String body) throws Exception {
        return mockMvc.perform(post(API_PATH + "/skill-versions/{versionId}/runs", versionId)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private long createRunId(
            TestActor actor,
            VersionDefinition version,
            String modelCode,
            String input,
            String clientRequestId) throws Exception {
        MvcResult result = createRun(actor.caller(), version.id(), runBody(modelCode, input, clientRequestId));
        return readLong(result.getResponse().getContentAsString(), "$.id");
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

    private VersionDefinition createVersion(RequestPostProcessor manager, String manifestJson) throws Exception {
        String code = "skill-" + uniqueSuffix();
        Map<String, Object> skillBody = new LinkedHashMap<>();
        skillBody.put("code", code);
        skillBody.put("name", "Execution skill");
        skillBody.put("description", "Skill used by execution tests");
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
        String publishedBody = published.getResponse().getContentAsString();
        long versionId = readLong(publishedBody, "$.versions[0].id");
        return new VersionDefinition(skillId, versionId);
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

    private ModelDefinition createModel(String protocol, String unitCost) {
        Instant now = Instant.now();
        String suffix = uniqueSuffix();
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Test provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Test model",
                "TEXT",
                new BigDecimal(unitCost),
                true,
                now));
        return new ModelDefinition(model.getModelCode());
    }

    private String runBody(String modelCode, String input, String clientRequestId) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("modelCode", modelCode);
        body.put("input", input);
        body.put("clientRequestId", clientRequestId);
        return objectMapper.writeValueAsString(body);
    }

    private int count(String sql, Object... args) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, args);
        assertThat(count).isNotNull();
        return count;
    }

    private static List<Long> itemIds(MvcResult result) throws Exception {
        List<Number> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
        return ids.stream().map(Number::longValue).toList();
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

    private record RecordedCall(TextProviderRequest request, boolean transactionActive, String runStateAtCall) {
    }

    @TestConfiguration
    static class TestTextProviderConfiguration {
        @Bean
        RecordingTextProviderClient skillRecordingTextProviderClient(JdbcTemplate jdbcTemplate) {
            return new RecordingTextProviderClient(jdbcTemplate);
        }

        @Bean
        FailingTextProviderClient skillFailingTextProviderClient() {
            return new FailingTextProviderClient();
        }

        @Bean
        EmptyResultTextProviderClient skillEmptyResultTextProviderClient() {
            return new EmptyResultTextProviderClient();
        }

        @Bean
        OversizedResultTextProviderClient skillOversizedResultTextProviderClient() {
            return new OversizedResultTextProviderClient();
        }

        @Bean
        ShortResultTextProviderClient skillShortResultTextProviderClient() {
            return new ShortResultTextProviderClient();
        }
    }

    static final class RecordingTextProviderClient implements TextProviderClient {
        private final JdbcTemplate jdbcTemplate;
        private final List<RecordedCall> calls = new CopyOnWriteArrayList<>();

        RecordingTextProviderClient(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        @Override
        public String protocol() {
            return RECORDING_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            String runState = jdbcTemplate.queryForObject(
                    "select concat(status, '/', billing_status) from rh_skill_run "
                            + "where model_code = ? order by id desc limit 1",
                    String.class,
                    request.modelCode());
            calls.add(new RecordedCall(
                    request, TransactionSynchronizationManager.isActualTransactionActive(), runState));
            return new TextProviderResult("Echo " + request.messages().getLast().content());
        }

        List<RecordedCall> callsFor(String modelCode) {
            return calls.stream()
                    .filter(call -> call.request().modelCode().equals(modelCode))
                    .toList();
        }
    }

    static final class FailingTextProviderClient implements TextProviderClient {
        private final AtomicInteger callCount = new AtomicInteger();

        @Override
        public String protocol() {
            return FAILING_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            callCount.incrementAndGet();
            throw new TextProviderException("PROVIDER_REQUEST_FAILED", "Text provider request failed (HTTP 503).");
        }

        int callCount() {
            return callCount.get();
        }
    }

    static final class EmptyResultTextProviderClient implements TextProviderClient {
        @Override
        public String protocol() {
            return EMPTY_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            return new TextProviderResult("   ");
        }
    }

    static final class OversizedResultTextProviderClient implements TextProviderClient {
        @Override
        public String protocol() {
            return OVERSIZED_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            return new TextProviderResult("x".repeat(100_001));
        }
    }

    static final class ShortResultTextProviderClient implements TextProviderClient {
        @Override
        public String protocol() {
            return SHORT_PROTOCOL;
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            return new TextProviderResult("done");
        }
    }
}

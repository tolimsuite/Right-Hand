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
import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.generation.service.ImageGenerationDispatcher;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(CanvasGenerationBindingIntegrationTest.TestProviderConfiguration.class)
class CanvasGenerationBindingIntegrationTest {
    private static final String PROVIDER_PROTOCOL = "canvas-binding-image";
    private static final String SUCCESS_URL = "https://cdn.example.test/canvas-binding.png";
    private static final String[] USER_PERMISSIONS = {
        "project:read",
        "project:write",
        "canvas:read",
        "canvas:write",
        "generation:submit",
        "generation:read",
        "billing:read"
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ImageGenerationDispatcher dispatcher;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Test
    void successfulGenerationWritesAssetBackToCanvasNodeWithIdempotentOperation() throws Exception {
        TestActor actor = createActor("canvas-bind-success", USER_PERMISSIONS);
        fundAccount(actor, "100.0000");
        ProjectDefinition project = createProject(actor.caller(), "Canvas generation binding");
        String nodeId = "image-node-" + UUID.randomUUID();
        createNode(actor.caller(), project.workspaceId(), nodeId);
        String modelCode = createModel(PROVIDER_PROTOCOL, "10.0000");
        String idempotencyKey = "bind-" + UUID.randomUUID();

        MvcResult created = mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(modelCode, idempotencyKey, project.workspaceId(), nodeId)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.workspaceId").value(project.workspaceId()))
                .andExpect(jsonPath("$.nodeId").value(nodeId))
                .andReturn();
        long taskId = readLong(created.getResponse().getContentAsString(), "$.id");

        assertThat(jdbcTemplate.queryForObject(
                "select project_id from rh_image_generation_task where id = ?", Long.class, taskId))
                .isEqualTo(project.id());
        assertThat(jdbcTemplate.queryForObject(
                "select workspace_id from rh_image_generation_task where id = ?", Long.class, taskId))
                .isEqualTo(project.workspaceId());
        assertThat(jdbcTemplate.queryForObject(
                "select node_id from rh_image_generation_task where id = ?", String.class, taskId))
                .isEqualTo(nodeId);

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();

        MvcResult taskResult = mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.resultUrl").value(SUCCESS_URL))
                .andReturn();
        long assetId = readLong(taskResult.getResponse().getContentAsString(), "$.resultAssetId");

        MvcResult workspaceResult = mockMvc.perform(get(API_PATH + "/workspaces/" + project.workspaceId())
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objects.length()").value(1))
                .andExpect(jsonPath("$.objects[0].objectId").value(nodeId))
                .andReturn();
        String workspaceBody = workspaceResult.getResponse().getContentAsString();
        assertThat(readLong(workspaceBody, "$.revision")).isEqualTo(2L);
        assertThat(readLong(workspaceBody, "$.eventSeq")).isEqualTo(2L);
        assertThat(readLong(workspaceBody, "$.objects[0].assetId")).isEqualTo(assetId);
        assertThat(readLong(workspaceBody, "$.objects[0].version")).isEqualTo(2L);

        MvcResult changesResult = mockMvc.perform(get(API_PATH + "/workspaces/" + project.workspaceId()
                        + "/changes?afterSeq=0&limit=10").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.lastEventSeq").value(2))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andReturn();
        String changesBody = changesResult.getResponse().getContentAsString();
        List<String> operationIds = JsonPath.read(changesBody, "$.items[*].operationId");
        assertThat(operationIds).contains("generation-result:" + taskId);
        assertThat((String) JsonPath.read(changesBody, "$.items[1].operationId"))
                .isEqualTo("generation-result:" + taskId);
        assertThat(readLong(changesBody, "$.items[1].revision")).isEqualTo(2L);
        assertThat(readLong(changesBody, "$.items[1].eventSeq")).isEqualTo(2L);
        assertThat(readLong(changesBody, "$.items[1].objects[0].assetId")).isEqualTo(assetId);
        assertThat(readLong(changesBody, "$.items[1].objects[0].version")).isEqualTo(2L);

        eventPublisher.publishEvent(new ImageGenerationCompletedEvent(
                taskId, actor.userId(), project.workspaceId(), nodeId, assetId, SUCCESS_URL));
        mockMvc.perform(get(API_PATH + "/workspaces/" + project.workspaceId()).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.eventSeq").value(2))
                .andExpect(jsonPath("$.objects[0].version").value(2));
        mockMvc.perform(get(API_PATH + "/workspaces/" + project.workspaceId() + "/changes?afterSeq=0&limit=10")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.lastEventSeq").value(2));
        assertThat(dispatcher.dispatchTask(taskId)).isFalse();
    }

    @Test
    void submissionRejectsTargetWithOnlyOneOfWorkspaceIdAndNodeId() throws Exception {
        TestActor actor = createActor("canvas-bind-pair", "generation:submit", "generation:read");
        String modelCode = createModel(PROVIDER_PROTOCOL, "0.0000");

        mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(modelCode, "pair-ws-" + UUID.randomUUID(), 123L, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_GENERATION_TARGET"));
        mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitWithNodeOnly(modelCode, "pair-node-" + UUID.randomUUID(), "node-1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_GENERATION_TARGET"));
        Integer taskCount = jdbcTemplate.queryForObject(
                "select count(*) from rh_image_generation_task where owner_user_id = ?",
                Integer.class,
                actor.userId());
        assertThat(taskCount).isZero();
    }

    @Test
    void submissionRejectsUnknownOrDeletedNodeAndForeignWorkspace() throws Exception {
        TestActor owner = createActor("canvas-bind-owner", USER_PERMISSIONS);
        fundAccount(owner, "100.0000");
        ProjectDefinition project = createProject(owner.caller(), "Canvas target validation");
        String nodeId = "image-node-" + UUID.randomUUID();
        createNode(owner.caller(), project.workspaceId(), nodeId);
        String modelCode = createModel(PROVIDER_PROTOCOL, "5.0000");

        String unknownKey = "bind-unknown-" + UUID.randomUUID();
        mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(modelCode, unknownKey, project.workspaceId(), "missing-node")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CANVAS_OBJECT_NOT_FOUND"));
        assertThat(taskCountByKey(unknownKey)).isZero();

        TestActor intruder = createActor("canvas-bind-intruder", "generation:submit", "generation:read");
        String foreignKey = "bind-foreign-" + UUID.randomUUID();
        mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(intruder.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(modelCode, foreignKey, project.workspaceId(), nodeId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));
        assertThat(taskCountByKey(foreignKey)).isZero();

        deleteNode(owner.caller(), project.workspaceId(), nodeId);
        String deletedKey = "bind-deleted-submit-" + UUID.randomUUID();
        mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(owner.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(modelCode, deletedKey, project.workspaceId(), nodeId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CANVAS_OBJECT_NOT_FOUND"));
        assertThat(taskCountByKey(deletedKey)).isZero();
    }

    @Test
    void generationSuccessSkipsWriteBackWhenNodeWasDeleted() throws Exception {
        TestActor actor = createActor("canvas-bind-deleted", USER_PERMISSIONS);
        fundAccount(actor, "100.0000");
        ProjectDefinition project = createProject(actor.caller(), "Canvas deleted node");
        String nodeId = "image-node-" + UUID.randomUUID();
        createNode(actor.caller(), project.workspaceId(), nodeId);
        String modelCode = createModel(PROVIDER_PROTOCOL, "10.0000");

        MvcResult created = mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(modelCode, "bind-deleted-" + UUID.randomUUID(),
                                project.workspaceId(), nodeId)))
                .andExpect(status().isCreated())
                .andReturn();
        long taskId = readLong(created.getResponse().getContentAsString(), "$.id");
        deleteNode(actor.caller(), project.workspaceId(), nodeId);

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.resultAssetId").isNumber());

        mockMvc.perform(get(API_PATH + "/workspaces/" + project.workspaceId()).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.eventSeq").value(2))
                .andExpect(jsonPath("$.objects.length()").value(0));
        MvcResult changesResult = mockMvc.perform(get(API_PATH + "/workspaces/" + project.workspaceId()
                        + "/changes?afterSeq=0&limit=10").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn();
        List<String> operationIds = JsonPath.read(
                changesResult.getResponse().getContentAsString(), "$.items[*].operationId");
        assertThat(operationIds).doesNotContain("generation-result:" + taskId);
    }

    @Test
    void submissionWithoutTargetStillSucceeds() throws Exception {
        TestActor actor = createActor("canvas-bind-plain", USER_PERMISSIONS);
        fundAccount(actor, "100.0000");
        String modelCode = createModel(PROVIDER_PROTOCOL, "10.0000");

        MvcResult created = mockMvc.perform(post(API_PATH + "/image-generations")
                        .with(actor.caller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody(modelCode, "plain-" + UUID.randomUUID(), null, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long taskId = readLong(created.getResponse().getContentAsString(), "$.id");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from rh_image_generation_task"
                        + " where id = ? and project_id is null and workspace_id is null and node_id is null",
                Integer.class,
                taskId)).isEqualTo(1);

        assertThat(dispatcher.dispatchTask(taskId)).isTrue();
        mockMvc.perform(get(API_PATH + "/image-generations/" + taskId).with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.resultUrl").value(SUCCESS_URL));
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        RequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(API_PATH + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(caller, userId);
    }

    private void fundAccount(TestActor actor, String amount) throws Exception {
        mockMvc.perform(get(API_PATH + "/billing/account").with(actor.caller())).andExpect(status().isOk());
        int updated = jdbcTemplate.update(
                "update rh_billing_account set available_balance = ?, frozen_balance = 0 where user_id = ?",
                new BigDecimal(amount),
                actor.userId());
        assertThat(updated).isEqualTo(1);
    }

    private ProjectDefinition createProject(RequestPostProcessor caller, String name) throws Exception {
        MvcResult result = mockMvc.perform(post(API_PATH + "/projects")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        return new ProjectDefinition(readLong(body, "$.id"), readLong(body, "$.workspaceId"));
    }

    private void createNode(RequestPostProcessor caller, long workspaceId, String nodeId) throws Exception {
        String body = "{\"operationId\":\"setup-" + UUID.randomUUID() + "\",\"mutations\":["
                + "{\"action\":\"UPSERT\",\"objectId\":\"" + nodeId + "\",\"objectType\":\"IMAGE\","
                + "\"content\":{\"title\":\"Result slot\",\"prompt\":\"A lighthouse\","
                + "\"x\":10,\"y\":20,\"width\":512,\"height\":512}}]}";
        mockMvc.perform(post(API_PATH + "/workspaces/" + workspaceId + "/operations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.eventSeq").value(1))
                .andExpect(jsonPath("$.objects[0].objectId").value(nodeId))
                .andExpect(jsonPath("$.objects[0].version").value(1));
    }

    private void deleteNode(RequestPostProcessor caller, long workspaceId, String nodeId) throws Exception {
        String body = "{\"operationId\":\"delete-" + UUID.randomUUID() + "\",\"mutations\":["
                + "{\"action\":\"DELETE\",\"objectId\":\"" + nodeId + "\"}]}";
        mockMvc.perform(post(API_PATH + "/workspaces/" + workspaceId + "/operations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.eventSeq").value(2));
    }

    private String createModel(String protocol, String unitCost) {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Test canvas binding provider",
                protocol,
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Test canvas binding model",
                "IMAGE",
                new BigDecimal(unitCost),
                true,
                now));
        return model.getModelCode();
    }

    private int taskCountByKey(String idempotencyKey) {
        return jdbcTemplate.queryForObject(
                "select count(*) from rh_image_generation_task where idempotency_key = ?",
                Integer.class,
                idempotencyKey);
    }

    private static String submitBody(
            String modelCode, String idempotencyKey, Long workspaceId, String nodeId) {
        String target = "";
        if (workspaceId != null && nodeId != null) {
            target = ",\"workspaceId\":" + workspaceId + ",\"nodeId\":\"" + nodeId + "\"";
        } else if (workspaceId != null) {
            target = ",\"workspaceId\":" + workspaceId;
        }
        return "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"A lighthouse\","
                + "\"size\":\"1024x1024\",\"idempotencyKey\":\"" + idempotencyKey + "\""
                + target + "}";
    }

    private static String submitWithNodeOnly(String modelCode, String idempotencyKey, String nodeId) {
        return "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"A lighthouse\","
                + "\"size\":\"1024x1024\",\"idempotencyKey\":\"" + idempotencyKey + "\","
                + "\"nodeId\":\"" + nodeId + "\"}";
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(RequestPostProcessor caller, long userId) {
    }

    private record ProjectDefinition(long id, long workspaceId) {
    }

    @TestConfiguration
    static class TestProviderConfiguration {
        @Bean
        ImageProviderClient canvasBindingImageProviderClient() {
            return new ImageProviderClient() {
                @Override
                public String protocol() {
                    return PROVIDER_PROTOCOL;
                }

                @Override
                public ImageProviderResult generate(ImageProviderRequest request) {
                    return new ImageProviderResult(SUCCESS_URL);
                }
            };
        }
    }
}

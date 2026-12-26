package cn.tolim.righthand.application.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HeartAsyncProgressTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicReference<String> submittedBody = new AtomicReference<>();
    private final AtomicReference<String> submittedIdempotencyKey = new AtomicReference<>();
    private final AtomicReference<String> taskAuthorization = new AtomicReference<>();
    private final AtomicReference<String> taskTenant = new AtomicReference<>();
    private final AtomicInteger generationPosts = new AtomicInteger();
    private HttpServer server;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String registryBody = "{\"version\":\"v1-test\",\"models\":[{\"route_key\":\""
                + videoConfig().getHeartRouteKey()
                + "\",\"status\":\"active\"}]}";
        server.createContext("/api/v1/models/registry", exchange -> {
            // Emulate a v2 Heart gateway: conditional/incremental reads are rejected with 501,
            // so the v3 RightHand client must transparently fall back to the full catalog.
            String query = exchange.getRequestURI().getRawQuery();
            if (query != null && query.startsWith("since=")) {
                respond(
                        exchange,
                        501,
                        "{\"error\":{\"code\":\"since_not_supported\",\"message\":\"incremental registry sync via since is not implemented\"}}");
                return;
            }
            respond(exchange, 200, registryBody);
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void accepts202WithHeartTaskIdThenReadsPollStatus() throws IOException {
        server.createContext("/api/v1/generation/tasks", exchange -> {
            submittedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            submittedIdempotencyKey.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            respond(exchange, 202, """
                    {"task_id":"task_abc","trace_id":"trace_1","status":"queued",
                     "execution_mode":"durable","accepted":true,"poll_url":"/api/v1/tasks/task_abc"}
                    """);
        });
        server.createContext("/api/v1/tasks/task_abc", exchange -> {
            taskAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            taskTenant.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
            respond(exchange, 200, "{\"task_id\":\"task_abc\",\"status\":\"running\",\"error\":null,\"output\":{}}");
        });

        HeartGatewayHttpClient client = client();
        HeartGatewayHttpClient.AcceptedGenerationTask accepted =
                client.acceptGenerationTask(Map.of("raw_prompt", "hello", "async_mode", true), "right-hand-77");

        assertEquals("task_abc", accepted.heartTaskId());
        assertEquals("/api/v1/tasks/task_abc", accepted.pollUrl());
        assertEquals("queued", accepted.status());
        assertEquals("durable", accepted.executionMode());
        assertEquals("right-hand-77", submittedIdempotencyKey.get());
        assertTrue(mapper.readTree(submittedBody.get()).path("async_mode").asBoolean());

        JsonNode polled = client.getGenerationTask(accepted.heartTaskId());
        assertEquals("task_abc", polled.path("task_id").asText());
        assertEquals("running", polled.path("status").asText());
        assertEquals("Bearer test-token", taskAuthorization.get());
        assertEquals("right-hand", taskTenant.get());
    }

    @Test
    void accepts202OnlyForCanvasMediaAndKeepsSyncPathOtherwise() throws IOException {
        server.createContext("/api/v1/generation/tasks", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            submittedBody.set(body);
            generationPosts.incrementAndGet();
            if (body.contains("\"async_mode\":true")) {
                respond(
                        exchange,
                        202,
                        "{\"task_id\":\"task_async_1\",\"status\":\"queued\",\"execution_mode\":\"durable\",\"poll_url\":\"/api/v1/tasks/task_async_1\"}");
            } else {
                respond(
                        exchange,
                        200,
                        "{\"task_id\":\"heart_sync_1\",\"status\":\"succeeded\",\"result\":{\"content\":\"https://cdn.example.test/v.mp4\",\"artifact_uri\":\"https://cdn.example.test/v.mp4\"}}");
            }
        });
        HeartOrchestrationService service = service();

        RightHandMediaTask canvasMedia = canvasTask();
        ProviderSubmitResult accepted = service.submit(canvasMedia, videoConfig());

        assertEquals(202, accepted.getSubmissionHttpStatus());
        assertEquals("task_async_1", accepted.getProviderTaskId());
        assertNull(accepted.getDirectUrl());
        assertNull(accepted.getDirectText());
        assertNull(accepted.getResultUrls());
        assertTrue(accepted.getRawResponse().contains("queued"));
        assertTrue(submittedBody.get().contains("\"async_mode\":true"));

        RightHandMediaTask nonCanvas = canvasTask();
        nonCanvas.setBizTaskType("GENERIC_GENERATION");
        ProviderSubmitResult synchronous = service.submit(nonCanvas, videoConfig());

        assertEquals(200, synchronous.getSubmissionHttpStatus());
        assertEquals("https://cdn.example.test/v.mp4", synchronous.getDirectUrl());
        assertFalse(submittedBody.get().contains("async_mode"));
        assertEquals(2, generationPosts.get());
    }

    @Test
    void fallsBackToSynchronousSubmissionWhenHeartIsNotDurable() throws IOException {
        server.createContext("/api/v1/generation/tasks", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            submittedBody.set(body);
            generationPosts.incrementAndGet();
            if (body.contains("async_mode")) {
                respond(
                        exchange,
                        409,
                        "{\"error\":{\"code\":\"async_generation_unavailable\",\"message\":\"durable required\"}}");
            } else {
                respond(
                        exchange,
                        200,
                        "{\"task_id\":\"heart_sync_1\",\"status\":\"succeeded\",\"result\":{\"content\":\"https://cdn.example.test/v.mp4\",\"artifact_uri\":\"https://cdn.example.test/v.mp4\"}}");
            }
        });
        HeartOrchestrationService service = service();

        ProviderSubmitResult fallback = service.submit(canvasTask(), videoConfig());

        assertEquals(200, fallback.getSubmissionHttpStatus());
        assertEquals("https://cdn.example.test/v.mp4", fallback.getDirectUrl());
        assertFalse(submittedBody.get().contains("async_mode"));
        assertEquals(2, generationPosts.get());
    }

    @Test
    void mapsQueuedRunningSucceededFailedTimeoutAndCanceledStates() throws IOException {
        HeartTaskStateService states = new HeartTaskStateService(client(), mapper);

        ProviderTaskResult queued = states.map(
                canvasTask(),
                mapper.readTree("{\"task_id\":\"t\",\"status\":\"queued\",\"output\":{\"accepted\":true}}"));
        assertEquals(MediaTaskStatus.PROCESSING.name(), queued.getStatus());
        assertEquals("queued", queued.getProviderStatus());
        assertTrue(queued.getQuerySuccessful());
        assertFalse(queued.getTerminalConfirmed());

        ProviderTaskResult running = states.map(
                canvasTask(),
                mapper.readTree("{\"task_id\":\"t\",\"status\":\"running\",\"output\":{\"accepted\":true}}"));
        assertEquals(MediaTaskStatus.PROCESSING.name(), running.getStatus());
        assertEquals("running", running.getProviderStatus());
        assertFalse(running.getTerminalConfirmed());

        ProviderTaskResult success = states.map(
                canvasTask(),
                mapper.readTree(
                        "{\"task_id\":\"t\",\"status\":\"success\",\"output\":{\"task_id\":\"t\",\"status\":\"succeeded\",\"result\":{\"content\":\"https://cdn.example.test/v.mp4\",\"artifact_uri\":\"https://cdn.example.test/v.mp4\"},\"usage\":{\"total_tokens\":12}}}"));
        assertEquals(MediaTaskStatus.SUCCEEDED.name(), success.getStatus());
        assertTrue(success.getTerminalConfirmed());
        assertEquals("https://cdn.example.test/v.mp4", success.getResultUrl());
        assertEquals(1, success.getResultUrls().size());
        assertEquals(1, success.getResultCount());
        assertEquals(12, ((Number) success.getUsage().get("total_tokens")).intValue());

        ProviderTaskResult failed = states.map(
                canvasTask(),
                mapper.readTree(
                        "{\"task_id\":\"t\",\"status\":\"failed\",\"error\":null,\"output\":{\"status\":\"failed\",\"failure_detail\":{\"error\":{\"code\":\"provider_http_error\",\"message\":\"provider invocation failed\"}}}}"));
        assertEquals(MediaTaskStatus.FAILED.name(), failed.getStatus());
        assertTrue(failed.getTerminalConfirmed());
        assertEquals(
                TaskErrorCode.UPSTREAM_SERVER_ERROR.name(),
                failed.getTaskError().getErrorCode());
        assertEquals("provider invocation failed", failed.getRawErrorMessage());
        assertEquals(
                TaskErrorCode.UPSTREAM_SERVER_ERROR.getUserMessage(),
                failed.getTaskError().getUserMessage());

        ProviderTaskResult timedOut = states.map(
                canvasTask(),
                mapper.readTree(
                        "{\"task_id\":\"t\",\"status\":\"timeout\",\"error\":\"task exceeded 800 ms\",\"output\":{\"status\":\"timeout\",\"error\":\"task exceeded 800 ms\"}}"));
        assertEquals(MediaTaskStatus.FAILED.name(), timedOut.getStatus());
        assertEquals(
                TaskErrorCode.UPSTREAM_TIMEOUT.name(), timedOut.getTaskError().getErrorCode());
        assertEquals(
                TaskErrorCode.UPSTREAM_TIMEOUT.getUserMessage(),
                timedOut.getTaskError().getUserMessage());

        ProviderTaskResult canceled = states.map(
                canvasTask(),
                mapper.readTree("{\"task_id\":\"t\",\"status\":\"canceled\",\"output\":{\"canceled\":true}}"));
        assertEquals(MediaTaskStatus.CANCELLED.name(), canceled.getStatus());
        assertTrue(canceled.getTerminalConfirmed());
        assertNotNull(canceled.getTaskError());
    }

    private HeartGatewayHttpClient client() {
        return new HeartGatewayHttpClient(properties(), mapper);
    }

    private HeartOrchestrationService service() {
        HeartGatewayHttpClient httpClient = client();
        return new HeartOrchestrationService(
                properties(), httpClient, new HeartModelRouteService(httpClient, mapper, null));
    }

    private HeartGatewayProperties properties() {
        HeartGatewayProperties properties = new HeartGatewayProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setServiceToken("test-token");
        properties.setTenantId("right-hand");
        return properties;
    }

    private static RightHandMediaTask canvasTask() {
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(77L);
        task.setUserId(7L);
        task.setBizTaskType("canvas_node");
        task.setMediaType("VIDEO");
        task.setPrompt("draw");
        task.setRequestJson("{\"prompt\":\"draw\",\"durationSeconds\":8}");
        return task;
    }

    private static AiModelConfigVo videoConfig() {
        AiModelConfigVo config = new AiModelConfigVo();
        config.setInvocationMode("HEART");
        config.setHeartRouteKey("tencent:pixverse-video-v5.6");
        config.setRealModelCode("pixverse-video-v5.6");
        config.setModelCode("pixverse-video-v5.6");
        config.setCapabilityCode("wand_pixverse_start_end_to_video");
        return config;
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}

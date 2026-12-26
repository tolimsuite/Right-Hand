package cn.tolim.righthand.application.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HeartOrchestrationServiceTest {
    private HttpServer server;
    private final AtomicReference<String> body = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/generation/tasks", exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, """
                    {
                      "task_id": "heart_task_1",
                      "status": "succeeded",
                      "result": {"content": "Hello from Heart", "artifact_uri": "provider://doubao/heart_task_1"},
                      "usage": {"total_tokens": 12}
                    }
                    """);
        });
        server.createContext("/api/v1/models/registry", exchange -> respond(exchange, 200, """
                {"version":"v1-test","models":[
                  {"route_key":"tencent:hy4-flash","status":"active"},
                  {"route_key":"tencent:kling-video-v4.5-preview","status":"active"},
                  {"route_key":"tencent:hy4-disabled","status":"disabled"}
                ]}
                """));
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void submitsRawPromptAndRouteKeyForText() throws IOException {
        HeartOrchestrationService service = service();
        AiModelConfigVo config = modelConfig();
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(42L);
        task.setUserId(7L);
        task.setMediaType("TEXT");
        task.setPrompt("hello");
        task.setRequestJson("{\"prompt\":\"hello\",\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}]}");

        ProviderSubmitResult result = service.submit(task, config);

        assertEquals("Hello from Heart", result.getDirectText());
        assertEquals("heart_task_1", result.getProviderTaskId());
        JsonNode sent = new ObjectMapper().readTree(body.get());
        assertEquals("hello", sent.path("raw_prompt").asText());
        assertEquals("tokenhub.text", sent.path("product").asText());
        assertEquals("tencent:hy4-flash", sent.path("route_key").asText());
        assertEquals("hy4-flash", sent.path("model").asText());
        assertTrue(sent.path("options").path("right_hand_task_id").isNumber());
        assertTrue(sent.path("parameters").isObject());
        assertEquals("hello", sent.path("parameters").path("prompt").asText());
        assertEquals(
                "user",
                sent.path("parameters").path("messages").get(0).path("role").asText());
        assertEquals("chat", sent.path("capability_code").asText());
        assertEquals("default", sent.path("binding_code").asText());
    }

    @Test
    void forwardsVideoSchemaValuesToHeartPayload() throws IOException {
        HeartOrchestrationService service = service();
        AiModelConfigVo config = modelConfig();
        config.setHeartRouteKey("tencent:kling-video-v4.5-preview");
        config.setRealModelCode("kling-video-v4.5-preview");
        config.setModelCode("kling-video-v4.5-preview");
        config.setCapabilityCode("video_generation");
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(43L);
        task.setUserId(7L);
        task.setMediaType("VIDEO");
        task.setPrompt("draw");
        task.setRequestJson(
                "{\"prompt\":\"draw\",\"durationSeconds\":8,\"aspectRatio\":\"16:9\",\"options\":{\"resolution\":\"1080p\"},\"audio\":true}");

        service.submit(task, config);

        JsonNode sent = new ObjectMapper().readTree(body.get());
        assertEquals("draw", sent.path("raw_prompt").asText());
        assertEquals("tokenhub.video", sent.path("product").asText());
        assertEquals(8000, sent.path("duration_ms").asInt());
        assertEquals("16:9", sent.path("aspect_ratio").asText());
        assertEquals(true, sent.path("audio").path("enabled").asBoolean());
        assertEquals(8, sent.path("parameters").path("durationSeconds").asInt());
        assertEquals("16:9", sent.path("parameters").path("aspectRatio").asText());
        assertEquals(
                "1080p",
                sent.path("parameters").path("options").path("resolution").asText());
    }

    private HeartOrchestrationService service() {
        HeartGatewayProperties properties = new HeartGatewayProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setServiceToken("test-token");
        HeartGatewayHttpClient client = new HeartGatewayHttpClient(properties, new ObjectMapper());
        HeartModelRouteService routes = new HeartModelRouteService(client, new ObjectMapper(), null);
        return new HeartOrchestrationService(properties, client, routes);
    }

    @Test
    void rejectsSubmissionWhenHeartRouteHasBeenRemoved() {
        HeartOrchestrationService service = service();
        AiModelConfigVo config = modelConfig();
        config.setHeartRouteKey("tencent:removed-route");
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(44L);
        task.setUserId(7L);
        task.setMediaType("TEXT");
        task.setPrompt("hello");
        task.setRequestJson("{\"prompt\":\"hello\"}");

        ServiceException error = assertThrows(ServiceException.class, () -> service.submit(task, config));

        assertEquals(409, error.getCode());
        assertTrue(error.getMessage().contains("tencent:removed-route"));
        assertNull(body.get());
    }

    @Test
    void rejectsSubmissionWhenHeartRouteIsNotActive() {
        HeartOrchestrationService service = service();
        AiModelConfigVo config = modelConfig();
        config.setHeartRouteKey("tencent:hy4-disabled");
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(45L);
        task.setUserId(7L);
        task.setMediaType("TEXT");
        task.setPrompt("hello");
        task.setRequestJson("{\"prompt\":\"hello\"}");

        ServiceException error = assertThrows(ServiceException.class, () -> service.submit(task, config));

        assertEquals(409, error.getCode());
        assertTrue(error.getMessage().contains("tencent:hy4-disabled"));
        assertNull(body.get());
    }

    private static AiModelConfigVo modelConfig() {
        AiModelConfigVo config = new AiModelConfigVo();
        config.setInvocationMode("HEART");
        config.setHeartRouteKey("tencent:hy4-flash");
        config.setRealModelCode("hy4-flash");
        config.setModelCode("hy4-flash");
        config.setCapabilityCode("chat");
        config.setBindingCode("default");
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

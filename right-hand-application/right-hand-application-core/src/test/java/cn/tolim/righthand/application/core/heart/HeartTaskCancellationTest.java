package cn.tolim.righthand.application.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HeartTaskCancellationTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> tenant = new AtomicReference<>();
    private final AtomicInteger cancelCalls = new AtomicInteger();
    private final AtomicInteger stateCalls = new AtomicInteger();
    private HttpServer server;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void cancelPostsWithServiceHeadersAndParsesAcceptedAndReplayOutcome() throws IOException {
        server.createContext("/api/v1/tasks/task_cancel_1/cancel", exchange -> {
            cancelCalls.incrementAndGet();
            method.set(exchange.getRequestMethod());
            path.set(exchange.getRequestURI().getPath());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            tenant.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
            boolean replay = cancelCalls.get() > 1;
            respond(exchange, 200, String.format("""
                            {"task_id":"task_cancel_1","status":"canceled","previous_status":"running","canceled":true,"idempotent_replay":%s}
                            """, replay));
        });

        HeartGatewayHttpClient.CancelGenerationTaskResult accepted = client().cancelGenerationTask("task_cancel_1");
        assertTrue(accepted.accepted());
        assertFalse(accepted.idempotentReplay());
        assertEquals("canceled", accepted.status());
        assertEquals("running", accepted.previousStatus());
        assertEquals("POST", method.get());
        assertEquals("/api/v1/tasks/task_cancel_1/cancel", path.get());
        assertEquals("Bearer test-token", authorization.get());
        assertEquals("right-hand", tenant.get());

        HeartGatewayHttpClient.CancelGenerationTaskResult replay = client().cancelGenerationTask("task_cancel_1");
        assertTrue(replay.accepted());
        assertTrue(replay.idempotentReplay());
        assertEquals(2, cancelCalls.get());
    }

    @Test
    void conflictQueriesRealHeartStateAndMapsSucceededWithoutCancellingIt() throws IOException {
        server.createContext("/api/v1/tasks/task_cancel_409/cancel", exchange -> {
            cancelCalls.incrementAndGet();
            respond(exchange, 409, """
                    {"error":{"code":"task_not_cancelable","message":"task is already in a terminal state","details":{"status":"success"}}}
                    """);
        });
        server.createContext("/api/v1/tasks/task_cancel_409", exchange -> {
            stateCalls.incrementAndGet();
            respond(exchange, 200, successBody("task_cancel_409"));
        });

        HeartGatewayHttpClient client = client();
        HeartTaskCancellationService service =
                new HeartTaskCancellationService(client, new HeartTaskStateService(client, mapper));

        HeartTaskCancellationService.CancelResult result = service.cancel(canvasTask("task_cancel_409"));

        assertEquals(HeartTaskCancellationService.Outcome.TERMINAL, result.outcome());
        ProviderTaskResult actual = result.providerResult();
        assertEquals(MediaTaskStatus.SUCCEEDED.name(), actual.getStatus());
        assertTrue(actual.getTerminalConfirmed());
        assertEquals("https://cdn.example.test/v.mp4", actual.getResultUrl());
        assertEquals(1, cancelCalls.get());
        assertEquals(1, stateCalls.get());
    }

    @Test
    void conflictWithStillRunningHeartTaskLeavesStateUnchanged() throws IOException {
        server.createContext("/api/v1/tasks/task_cancel_running/cancel", exchange -> {
            cancelCalls.incrementAndGet();
            respond(exchange, 409, """
                    {"error":{"code":"task_not_cancelable"}}
                    """);
        });
        server.createContext("/api/v1/tasks/task_cancel_running", exchange -> {
            stateCalls.incrementAndGet();
            respond(exchange, 200, """
                    {"task_id":"task_cancel_running","status":"running"}
                    """);
        });

        HeartGatewayHttpClient client = client();
        HeartTaskCancellationService service =
                new HeartTaskCancellationService(client, new HeartTaskStateService(client, mapper));

        HeartTaskCancellationService.CancelResult result = service.cancel(canvasTask("task_cancel_running"));

        assertEquals(HeartTaskCancellationService.Outcome.IN_PROGRESS, result.outcome());
        assertNull(result.providerResult());
        assertEquals(1, stateCalls.get());
    }

    @Test
    void unsupportedCancelThrowsReadableServiceException() throws IOException {
        server.createContext("/api/v1/tasks/task_cancel_unsupported/cancel", exchange -> {
            cancelCalls.incrementAndGet();
            respond(exchange, 409, """
                    {"error":{"code":"task_cancel_unsupported","message":"task engine unsupported"}}
                    """);
        });
        HeartGatewayHttpClient client = client();
        HeartTaskCancellationService service =
                new HeartTaskCancellationService(client, new HeartTaskStateService(client, mapper));

        ServiceException failure =
                assertThrows(ServiceException.class, () -> service.cancel(canvasTask("task_cancel_unsupported")));

        assertEquals(
                Messages.get("error.application_core.heart.heart_task_cancellation_service.2"), failure.getMessage());
        assertEquals(0, stateCalls.get());
    }

    @Test
    void cancelServerFailureThrowsReadableServiceException() throws IOException {
        server.createContext("/api/v1/tasks/task_cancel_500/cancel", exchange -> {
            cancelCalls.incrementAndGet();
            respond(exchange, 503, """
                    {"error":{"code":"provider_unavailable","message":"down"}}
                    """);
        });
        HeartGatewayHttpClient client = client();
        HeartTaskCancellationService service =
                new HeartTaskCancellationService(client, new HeartTaskStateService(client, mapper));

        ServiceException failure =
                assertThrows(ServiceException.class, () -> service.cancel(canvasTask("task_cancel_500")));

        assertTrue(failure.getMessage().contains("503"));
        assertTrue(failure.getMessage().contains("provider_unavailable"));
        assertEquals(0, stateCalls.get());
    }

    @Test
    void acceptedCancelWithInvalidTaskStateFailsInsteadOfGuessing() throws IOException {
        server.createContext("/api/v1/tasks/task_cancel_invalid/cancel", exchange -> respond(exchange, 200, """
                {"task_id":"task_cancel_invalid","status":"running","canceled":true,"idempotent_replay":false}
                """));
        HeartGatewayHttpClient client = client();
        HeartTaskCancellationService service =
                new HeartTaskCancellationService(client, new HeartTaskStateService(client, mapper));

        ServiceException failure =
                assertThrows(ServiceException.class, () -> service.cancel(canvasTask("task_cancel_invalid")));

        assertEquals(
                Messages.get("error.application_core.heart.heart_task_cancellation_service.1"), failure.getMessage());
    }

    private HeartGatewayHttpClient client() {
        HeartGatewayProperties properties = new HeartGatewayProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setServiceToken("test-token");
        properties.setTenantId("right-hand");
        return new HeartGatewayHttpClient(properties, mapper);
    }

    private static RightHandMediaTask canvasTask(String heartTaskId) {
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(77L);
        task.setUserId(7L);
        task.setBizTaskType("canvas_node");
        task.setMediaType("VIDEO");
        task.setStatus("RUNNING");
        task.setDispatchMode("HEART_ASYNC");
        task.setProviderTaskId(heartTaskId);
        return task;
    }

    private static String successBody(String taskId) {
        return "{\"task_id\":\"" + taskId
                + "\",\"status\":\"success\",\"output\":{\"result\":{\"content\":\"https://cdn.example.test/v.mp4\",\"artifact_uri\":\"https://cdn.example.test/v.mp4\"}}}";
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}

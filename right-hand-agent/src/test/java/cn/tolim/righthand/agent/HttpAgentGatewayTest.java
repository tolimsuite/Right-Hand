package cn.tolim.righthand.agent;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.InternalAuth;
import cn.tolim.righthand.communal.web.RequestContext;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import cn.tolim.righthand.communal.web.TraceHeaders;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpAgentGatewayTest {

    private static final String BASE_URL = "http://agent.test";
    private static final String TOKEN = "internal-secret";
    private static final String TASK_ID = "11111111-1111-4111-8111-111111111111";
    private static final String CANVAS_ID = "22222222-2222-4222-8222-222222222222";
    private static final String OPERATION_ID = "33333333-3333-4333-8333-333333333333";
    private static final String SHA = "a".repeat(64);
    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");

    private MockRestServiceServer server;
    private HttpAgentGateway gateway;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        gateway = new HttpAgentGateway(builder.build(), BASE_URL, TOKEN);
    }

    @Test
    void postsTheRunRequestAndParsesTheSuccessfulResponse() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(InternalAuth.TOKEN_HEADER, TOKEN))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "taskId": "11111111-1111-4111-8111-111111111111",
                          "canvasId": "22222222-2222-4222-8222-222222222222",
                          "canvasVersion": 7,
                          "prompt": "draw a chart",
                          "options": {"model": "fast"}
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "taskId": "11111111-1111-4111-8111-111111111111",
                          "status": "SUCCEEDED",
                          "operations": [
                            {
                              "operationId": "33333333-3333-4333-8333-333333333333",
                              "taskId": "11111111-1111-4111-8111-111111111111",
                              "type": "element.add",
                              "target": {"canvasId": "22222222-2222-4222-8222-222222222222"},
                              "params": {"text": "hello"},
                              "idempotencyKey": "task-1-op-1",
                              "canvasVersion": 7
                            }
                          ],
                          "replayed": true
                        }
                        """, MediaType.APPLICATION_JSON));

        AgentRunResult result = gateway.run(task(), null);

        assertTrue(result.succeeded());
        assertTrue(result.replayed());
        assertEquals(1, result.operations().size());
        Operation operation = result.operations().getFirst();
        assertEquals(OPERATION_ID, operation.operationId().value());
        assertEquals("element.add", operation.type());
        assertEquals(CANVAS_ID, operation.target().canvasId().value());
        assertNull(operation.target().elementId());
        server.verify();
    }

    @Test
    void sendsTheResumeCheckpointWithCanonicalIdentifiers() {
        TaskCheckpoint resumeFrom = new TaskCheckpoint(List.of("provider-1"),
                List.of(new CheckpointArtifact("file:///artifact.md", SHA, null)), "resume-1", NOW);
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs"))
                .andExpect(content().json("""
                        {
                          "taskId": "11111111-1111-4111-8111-111111111111",
                          "canvasId": "22222222-2222-4222-8222-222222222222",
                          "canvasVersion": 7,
                          "prompt": "draw a chart",
                          "checkpoint": {
                            "providerTaskIds": ["provider-1"],
                            "artifacts": [{"uri": "file:///artifact.md", "sha256": "%s"}],
                            "resumeToken": "resume-1",
                            "updatedAt": "2026-12-11T00:00:00Z"
                          }
                        }
                        """.formatted(SHA)))
                .andRespond(withSuccess(succeededResponse(), MediaType.APPLICATION_JSON));

        AgentRunResult result = gateway.run(task(), resumeFrom);

        assertTrue(result.succeeded());
        assertEquals(List.of(), result.operations());
        server.verify();
    }

    @Test
    void mapsConflictToRunInProgress() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs"))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        BizException exception = assertThrows(BizException.class, () -> gateway.run(task(), null));

        assertEquals(AgentErrorCode.RUN_IN_PROGRESS, exception.errorCode());
        assertEquals(List.of(TASK_ID), exception.arguments());
        assertNull(exception.getCause());
        server.verify();
    }

    @Test
    void mapsUnhandledStatusToRequestFailed() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        BizException exception = assertThrows(BizException.class, () -> gateway.run(task(), null));

        assertEquals(AgentErrorCode.REQUEST_FAILED, exception.errorCode());
        assertEquals(List.of(500), exception.arguments());
        server.verify();
    }

    @Test
    void wrapsTransportFailureAsRequestFailedWithCause() {
        HttpAgentGateway unavailable = new HttpAgentGateway(RestClient.builder()
                .requestFactory((uri, requestMethod) -> {
                    throw new IOException("connection refused");
                })
                .build(), BASE_URL, TOKEN);

        BizException exception = assertThrows(BizException.class, () -> unavailable.run(task(), null));

        assertEquals(AgentErrorCode.REQUEST_FAILED, exception.errorCode());
        assertInstanceOf(RestClientException.class, exception.getCause());
        assertInstanceOf(IOException.class, exception.getCause().getCause());
    }

    @Test
    void rejectsMalformedSuccessBody() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs"))
                .andRespond(withSuccess("not-json", MediaType.APPLICATION_JSON));

        BizException exception = assertThrows(BizException.class, () -> gateway.run(task(), null));

        assertEquals(AgentErrorCode.INVALID_RESPONSE, exception.errorCode());
        assertNotNull(exception.getCause());
        server.verify();
    }

    @Test
    void normalizesTrailingSlashInBaseUrl() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer trailingSlashServer = MockRestServiceServer.bindTo(builder).build();
        HttpAgentGateway trailingSlashGateway = new HttpAgentGateway(builder.build(), BASE_URL + "/", TOKEN);
        trailingSlashServer.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs"))
                .andRespond(withSuccess(succeededResponse(), MediaType.APPLICATION_JSON));

        AgentRunResult result = trailingSlashGateway.run(task(), null);

        assertTrue(result.succeeded());
        assertFalse(result.replayed());
        trailingSlashServer.verify();
    }

    @Test
    void rejectsBlankBaseUrl() {
        BizException exception = assertThrows(BizException.class,
                () -> new HttpAgentGateway(RestClient.create(), " ", TOKEN));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void propagatesTheTraceIdHeaderFromTheRequestContext() {
        RequestContextHolder.open(RequestContext.of("trace-1"));
        try {
            server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs"))
                    .andExpect(header(TraceHeaders.TRACE_ID, "trace-1"))
                    .andRespond(withSuccess(succeededResponse(), MediaType.APPLICATION_JSON));

            gateway.run(task(), null);

            server.verify();
        } finally {
            RequestContextHolder.clear();
        }
    }

    @Test
    void omitsTheTokenHeaderWhenNoInternalTokenIsConfigured() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer anonymousServer = MockRestServiceServer.bindTo(builder).build();
        HttpAgentGateway anonymousGateway = new HttpAgentGateway(builder.build(), BASE_URL, " ");
        anonymousServer.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs"))
                .andExpect(request -> assertNull(request.getHeaders().getFirst(InternalAuth.TOKEN_HEADER)))
                .andExpect(request -> assertNull(request.getHeaders().getFirst(TraceHeaders.TRACE_ID)))
                .andRespond(withSuccess(succeededResponse(), MediaType.APPLICATION_JSON));

        anonymousGateway.run(task(), null);

        anonymousServer.verify();
    }

    @Test
    void postsTheCancelRequestAndTreatsNoContentAsSuccess() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/" + TASK_ID + "/cancel"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(InternalAuth.TOKEN_HEADER, TOKEN))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        gateway.cancel(Id.of(TASK_ID));

        server.verify();
    }

    @Test
    void treatsAnUnknownRunAsAlreadyCancelled() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/" + TASK_ID + "/cancel"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        gateway.cancel(Id.of(TASK_ID));

        server.verify();
    }

    @Test
    void mapsCancelConflictToCancellationRejected() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/" + TASK_ID + "/cancel"))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        BizException exception = assertThrows(BizException.class, () -> gateway.cancel(Id.of(TASK_ID)));

        assertEquals(AgentErrorCode.CANCELLATION_REJECTED, exception.errorCode());
        assertEquals(List.of(TASK_ID), exception.arguments());
        assertNull(exception.getCause());
        server.verify();
    }

    @Test
    void mapsUnhandledCancelStatusToRequestFailed() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/" + TASK_ID + "/cancel"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        BizException exception = assertThrows(BizException.class, () -> gateway.cancel(Id.of(TASK_ID)));

        assertEquals(AgentErrorCode.REQUEST_FAILED, exception.errorCode());
        assertEquals(List.of(500), exception.arguments());
        server.verify();
    }

    @Test
    void wrapsCancelTransportFailureAsRequestFailedWithCause() {
        HttpAgentGateway unavailable = new HttpAgentGateway(RestClient.builder()
                .requestFactory((uri, requestMethod) -> {
                    throw new IOException("connection refused");
                })
                .build(), BASE_URL, TOKEN);

        BizException exception = assertThrows(BizException.class, () -> unavailable.cancel(Id.of(TASK_ID)));

        assertEquals(AgentErrorCode.REQUEST_FAILED, exception.errorCode());
        assertInstanceOf(RestClientException.class, exception.getCause());
        assertInstanceOf(IOException.class, exception.getCause().getCause());
    }

    @Test
    void rejectsACancelWithoutATaskId() {
        BizException exception = assertThrows(BizException.class, () -> gateway.cancel(null));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void returnsTheApprovalBlockedFailureWithItsResumeCheckpoint() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs"))
                .andRespond(withSuccess("""
                        {
                          "taskId": "11111111-1111-4111-8111-111111111111",
                          "status": "FAILED",
                          "operations": [],
                          "error": {"code": "AGENT_TOOL_APPROVAL_REQUIRED",
                                    "message": "tool_approval_required: probe token-1"},
                          "checkpoint": {
                            "providerTaskIds": [],
                            "artifacts": [],
                            "resumeToken": "resume-approval",
                            "updatedAt": "2026-12-11T00:00:00Z"
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        AgentRunResult result = gateway.run(task(), null);

        assertFalse(result.succeeded());
        assertEquals("AGENT_TOOL_APPROVAL_REQUIRED", result.failure().code());
        assertEquals("tool_approval_required: probe token-1", result.failure().message());
        assertEquals("resume-approval", result.checkpoint().resumeToken());
        server.verify();
    }

    @Test
    void streamsTheApprovalBlockedCompletionWithItsCheckpoint() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/stream"))
                .andRespond(withSuccess("""
                        event: run.completed
                        data: {"taskId":"%s","status":"FAILED","operations":[],"error":{"code":"AGENT_TOOL_APPROVAL_REQUIRED","message":"tool_approval_required: probe token-1"},"checkpoint":{"providerTaskIds":[],"artifacts":[],"resumeToken":"resume-approval","updatedAt":"2026-12-11T00:00:00Z"}}

                        """.formatted(TASK_ID), MediaType.TEXT_EVENT_STREAM));

        AgentRunResult result = gateway.runStreaming(task(), null, (channel, delta) -> {
        });

        assertFalse(result.succeeded());
        assertEquals("AGENT_TOOL_APPROVAL_REQUIRED", result.failure().code());
        assertEquals("resume-approval", result.checkpoint().resumeToken());
        server.verify();
    }

    private static Task task() {
        Map<String, Object> options = Map.of("model", "fast");
        return new Task(Id.of(TASK_ID), Id.of(CANVAS_ID), 7, "draw a chart", null, null, options,
                TaskStatus.PENDING, null, null, 0, NOW);
    }

    @Test
    void streamsDeltasAndReturnsTheCompletedResponse() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/stream"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(InternalAuth.TOKEN_HEADER, TOKEN))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andRespond(withSuccess("""
                        event: run.delta
                        data: {"taskId":"%s","seq":1,"channel":"plan","delta":"Plan"}

                        event: run.delta
                        data: {"taskId":"%s","seq":2,"channel":"text","delta":"hello"}

                        event: run.completed
                        data: {"taskId":"%s","status":"SUCCEEDED","operations":[]}

                        """.formatted(TASK_ID, TASK_ID, TASK_ID), MediaType.TEXT_EVENT_STREAM));
        List<String> deltas = new ArrayList<>();

        AgentRunResult result = gateway.runStreaming(task(), null,
                (channel, delta) -> deltas.add(channel.wireValue() + ":" + delta));

        assertTrue(result.succeeded());
        assertEquals(List.of("plan:Plan", "text:hello"), deltas);
        server.verify();
    }

    @Test
    void rejectsOutOfOrderStreamDeltas() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/stream"))
                .andRespond(withSuccess("""
                        event: run.delta
                        data: {"taskId":"%s","seq":2,"channel":"text","delta":"hello"}

                        event: run.completed
                        data: {"taskId":"%s","status":"SUCCEEDED","operations":[]}

                        """.formatted(TASK_ID, TASK_ID), MediaType.TEXT_EVENT_STREAM));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.runStreaming(task(), null, (channel, delta) -> {
                }));

        assertEquals(AgentErrorCode.INVALID_RESPONSE, exception.errorCode());
    }

    @Test
    void rejectsAStreamWithoutCompletion() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/stream"))
                .andRespond(withSuccess("""
                        event: run.delta
                        data: {"taskId":"%s","seq":1,"channel":"text","delta":"hello"}

                        """.formatted(TASK_ID), MediaType.TEXT_EVENT_STREAM));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.runStreaming(task(), null, (channel, delta) -> {
                }));

        assertEquals(AgentErrorCode.INVALID_RESPONSE, exception.errorCode());
        server.verify();
    }

    @Test
    void mapsStreamingConflictToRunInProgress() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/stream"))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.runStreaming(task(), null, (channel, delta) -> {
                }));

        assertEquals(AgentErrorCode.RUN_IN_PROGRESS, exception.errorCode());
    }

    @Test
    void deliversDeltasBeforeTheStreamCompletes() throws Exception {
        CountDownLatch firstDeltaSeen = new CountDownLatch(1);
        HttpServer streamingServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        streamingServer.createContext("/apis/right-hand.tolim.cn/v1/runs/stream", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", MediaType.TEXT_EVENT_STREAM_VALUE);
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream body = exchange.getResponseBody()) {
                writeChunk(body, "event: run.delta\ndata: {\"taskId\":\"" + TASK_ID
                        + "\",\"seq\":1,\"channel\":\"text\",\"delta\":\"first\"}\n\n");
                // A buffering client never observes this delta before the response closes.
                try {
                    if (!firstDeltaSeen.await(5, TimeUnit.SECONDS)) {
                        return;
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
                writeChunk(body, "event: run.delta\ndata: {\"taskId\":\"" + TASK_ID
                        + "\",\"seq\":2,\"channel\":\"text\",\"delta\":\"second\"}\n\n");
                writeChunk(body, "event: run.completed\ndata: {\"taskId\":\"" + TASK_ID
                        + "\",\"status\":\"SUCCEEDED\",\"operations\":[]}\n\n");
            }
        });
        streamingServer.start();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            HttpAgentGateway streamingGateway = new HttpAgentGateway(RestClient.builder().build(),
                    "http://127.0.0.1:" + streamingServer.getAddress().getPort(), TOKEN);
            List<String> deltas = new ArrayList<>();
            Future<AgentRunResult> future = executor.submit(() -> streamingGateway.runStreaming(task(), null,
                    (channel, delta) -> {
                        deltas.add(channel.wireValue() + ":" + delta);
                        firstDeltaSeen.countDown();
                    }));

            assertTrue(firstDeltaSeen.await(5, TimeUnit.SECONDS));
            AgentRunResult result = future.get(5, TimeUnit.SECONDS);
            assertTrue(result.succeeded());
            assertEquals(List.of("text:first", "text:second"), deltas);
        } finally {
            executor.shutdownNow();
            streamingServer.stop(0);
        }
    }

    private static void writeChunk(OutputStream body, String chunk) throws IOException {
        body.write(chunk.getBytes(StandardCharsets.UTF_8));
        body.flush();
    }

    private static String succeededResponse() {
        return """
                {
                  "taskId": "11111111-1111-4111-8111-111111111111",
                  "status": "SUCCEEDED",
                  "operations": []
                }
                """;
    }
}

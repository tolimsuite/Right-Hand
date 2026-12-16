package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
import com.righthand.realtime.RealtimeChannels;
import com.righthand.realtime.RealtimeHub;
import com.righthand.realtime.RealtimeSignal;
import com.righthand.realtime.RealtimeTicket;
import com.righthand.realtime.RealtimeTicketService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.realtime.RealtimeHandshakeInterceptor;
import com.righthand.server.realtime.RealtimeWebSocketHandler;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RealtimeWebSocketIntegrationTest {
    private static final String PROJECTS = ApiPaths.API_V1 + "/projects";
    private static final String WORKSPACES = ApiPaths.API_V1 + "/workspaces";
    private static final String IMAGE_GENERATIONS = ApiPaths.API_V1 + "/image-generations";
    private static final String REALTIME_PATH = "/ws/realtime";
    private static final String[] CANVAS_PERMISSIONS = {
        "project:read", "project:write", "canvas:read", "canvas:write"
    };
    private static final String[] OWNER_PERMISSIONS = {
        "project:read", "project:write", "canvas:read", "canvas:write",
        "generation:submit", "generation:read"
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RealtimeHub realtimeHub;

    @Autowired
    private RealtimeTicketService ticketService;

    @Autowired
    private RealtimeWebSocketHandler webSocketHandler;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @LocalServerPort
    private int port;

    @Test
    void ticketEndpointsEnforcePermissionsOwnershipAndResourceExistence() throws Exception {
        TestActor owner = createActor("ticket-owner", OWNER_PERMISSIONS);
        Workspace workspace = createProject(owner.caller());
        long taskId = submitGeneration(owner.caller(), createZeroCostImageModel());
        TestActor foreign = createActor("ticket-foreign", "canvas:read", "generation:read");
        TestActor canvasOnly = createActor("ticket-canvas-only", "canvas:read");
        TestActor generationOnly = createActor("ticket-generation-only", "generation:read");
        String generationPath = IMAGE_GENERATIONS + "/" + taskId + "/events/ticket";
        String workspacePath = WORKSPACES + "/" + workspace.workspaceId() + "/changes/ticket";
        int ticketsBefore = ticketService.activeTicketCount();

        mockMvc.perform(post(generationPath))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post(workspacePath))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post(generationPath).with(canvasOnly.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(workspacePath).with(generationOnly.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(post(generationPath).with(foreign.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GENERATION_ACCESS_DENIED"));
        mockMvc.perform(post(workspacePath).with(foreign.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));
        mockMvc.perform(post(IMAGE_GENERATIONS + "/" + Long.MAX_VALUE + "/events/ticket")
                        .with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GENERATION_TASK_NOT_FOUND"));
        mockMvc.perform(post(WORKSPACES + "/" + Long.MAX_VALUE + "/changes/ticket")
                        .with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WORKSPACE_NOT_FOUND"));

        assertThat(ticketService.activeTicketCount()).isEqualTo(ticketsBefore);
        assertThat(realtimeHub.subscriberCount(RealtimeChannels.workspace(workspace.workspaceId()))).isZero();
        assertThat(realtimeHub.subscriberCount(RealtimeChannels.imageGeneration(taskId))).isZero();
    }

    @Test
    void ticketEndpointsIssueChannelBoundTicketsForAuthorizedOwners() throws Exception {
        TestActor owner = createActor("ticket-issuer", OWNER_PERMISSIONS);
        Workspace workspace = createProject(owner.caller());
        long taskId = submitGeneration(owner.caller(), createZeroCostImageModel());
        int ticketsBefore = ticketService.activeTicketCount();

        MvcResult workspaceResult = mockMvc.perform(
                        post(WORKSPACES + "/" + workspace.workspaceId() + "/changes/ticket")
                                .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.ticket").isString())
                .andExpect(jsonPath("$.expiresAt").isString())
                .andExpect(jsonPath("$.channel").value(RealtimeChannels.workspace(workspace.workspaceId())))
                .andReturn();
        Map<String, Object> workspaceBody = JsonPath.read(
                workspaceResult.getResponse().getContentAsString(), "$");
        assertThat(workspaceBody).containsOnlyKeys("ticket", "expiresAt", "channel");
        assertThat(Instant.parse((String) workspaceBody.get("expiresAt"))).isAfter(Instant.now());
        RealtimeTicket workspaceTicket = ticketService.consume((String) workspaceBody.get("ticket")).orElseThrow();
        assertThat(workspaceTicket.channel()).isEqualTo(RealtimeChannels.workspace(workspace.workspaceId()));
        assertThat(ticketService.consume(workspaceTicket.ticket())).isEmpty();

        MvcResult generationResult = mockMvc.perform(
                        post(IMAGE_GENERATIONS + "/" + taskId + "/events/ticket")
                                .with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.ticket").isString())
                .andExpect(jsonPath("$.expiresAt").isString())
                .andExpect(jsonPath("$.channel").value(RealtimeChannels.imageGeneration(taskId)))
                .andReturn();
        Map<String, Object> generationBody = JsonPath.read(
                generationResult.getResponse().getContentAsString(), "$");
        assertThat(generationBody).containsOnlyKeys("ticket", "expiresAt", "channel");
        assertThat(Instant.parse((String) generationBody.get("expiresAt"))).isAfter(Instant.now());
        RealtimeTicket generationTicket =
                ticketService.consume((String) generationBody.get("ticket")).orElseThrow();
        assertThat(generationTicket.channel()).isEqualTo(RealtimeChannels.imageGeneration(taskId));
        assertThat(ticketService.activeTicketCount()).isEqualTo(ticketsBefore);
    }

    @Test
    void websocketReceivesConnectedAndSignalFramesThenUnsubscribesOnClose() throws Exception {
        TestActor actor = createActor("ws-stream", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        String channel = RealtimeChannels.workspace(workspace.workspaceId());
        TicketResponse ticket = issueWorkspaceTicket(actor, workspace.workspaceId());

        ConnectedSocket connected = connect(ticket.ticket());
        try {
            awaitMessages(connected.listener(), 1);
            assertThat(connected.listener().messages()).hasSize(1);
            Map<String, Object> connectedFrame = JsonPath.read(
                    connected.listener().messages().getFirst(), "$");
            assertThat(connectedFrame).containsOnlyKeys("type", "channel", "expiresAt");
            assertThat(connectedFrame.get("type")).isEqualTo("connected");
            assertThat(connectedFrame.get("channel")).isEqualTo(channel);
            assertThat(Instant.parse((String) connectedFrame.get("expiresAt")))
                    .isEqualTo(ticket.expiresAt());
            assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);

            applyUpsert(actor.caller(), workspace.workspaceId(), "node-1");

            awaitMessages(connected.listener(), 2);
            assertThat(connected.listener().messages()).hasSize(2);
            Map<String, Object> signalFrame = JsonPath.read(
                    connected.listener().messages().get(1), "$");
            assertThat(signalFrame).containsOnlyKeys("type", "channel", "seq");
            assertThat(signalFrame.get("type")).isEqualTo("signal");
            assertThat(signalFrame.get("channel")).isEqualTo(channel);
            assertThat(((Number) signalFrame.get("seq")).longValue()).isEqualTo(1L);
            assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);
        } finally {
            connected.socket().sendClose(WebSocket.NORMAL_CLOSURE, "test complete")
                    .get(5, TimeUnit.SECONDS);
        }

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());
        assertThat(connected.listener().messages()).hasSize(2);
    }

    @Test
    void websocketHandshakeRejectsMissingInvalidAndReusedTickets() throws Exception {
        TestActor actor = createActor("ws-ticket-rejected", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        String channel = RealtimeChannels.workspace(workspace.workspaceId());
        TicketResponse ticket = issueWorkspaceTicket(actor, workspace.workspaceId());

        assertThat(rejectedHandshake(realtimePath(null)).getResponse().statusCode()).isEqualTo(401);
        assertThat(rejectedHandshake(realtimePath("unknown-ticket")).getResponse().statusCode())
                .isEqualTo(401);

        ConnectedSocket connected = connect(ticket.ticket());
        try {
            awaitMessages(connected.listener(), 1);
            assertThat(rejectedHandshake(realtimePath(ticket.ticket())).getResponse().statusCode())
                    .isEqualTo(401);
        } finally {
            connected.socket().sendClose(WebSocket.NORMAL_CLOSURE, "test complete")
                    .get(5, TimeUnit.SECONDS);
        }
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());
        assertThat(rejectedHandshake(realtimePath(ticket.ticket())).getResponse().statusCode())
                .isEqualTo(401);
    }

    @Test
    void handshakeInterceptorRejectsExpiredTicketsAndStoresBoundChannelAttributes() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        RealtimeTicketService tickets = new RealtimeTicketService(clock, 30_000);
        RealtimeHandshakeInterceptor interceptor = new RealtimeHandshakeInterceptor(tickets);
        WebSocketHandler wsHandler = mock(WebSocketHandler.class);

        RealtimeTicket expired = tickets.issue(RealtimeChannels.workspace(11));
        clock.advance(Duration.ofMillis(30_000));
        HandshakeResult expiredAttempt = handshake(interceptor, wsHandler, realtimePath(expired.ticket()));
        assertThat(expiredAttempt.accepted()).isFalse();
        assertThat(expiredAttempt.response().getStatus()).isEqualTo(401);
        assertThat(expiredAttempt.attributes()).isEmpty();

        RealtimeTicket valid = tickets.issue(RealtimeChannels.workspace(11));
        HandshakeResult accepted = handshake(interceptor, wsHandler, realtimePath(valid.ticket()));
        assertThat(accepted.accepted()).isTrue();
        assertThat(accepted.attributes())
                .containsEntry(RealtimeHandshakeInterceptor.CHANNEL_ATTRIBUTE, valid.channel())
                .containsEntry(RealtimeHandshakeInterceptor.TICKET_EXPIRES_AT_ATTRIBUTE, valid.expiresAt());

        HandshakeResult reused = handshake(interceptor, wsHandler, realtimePath(valid.ticket()));
        assertThat(reused.accepted()).isFalse();
        assertThat(reused.response().getStatus()).isEqualTo(401);

        HandshakeResult missing = handshake(interceptor, wsHandler, realtimePath(null));
        assertThat(missing.accepted()).isFalse();
        assertThat(missing.response().getStatus()).isEqualTo(401);
    }

    @Test
    void unauthenticatedBusinessApiRemainsRejected() throws Exception {
        mockMvc.perform(get(ApiPaths.API_V1 + "/identity/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void handlerUnsubscribesWhenTransportErrorClosesSession() throws Exception {
        String channel = RealtimeChannels.workspace(987_654);
        WebSocketSession session = mock(WebSocketSession.class);
        Map<String, Object> attributes = new ConcurrentHashMap<>();
        attributes.put(RealtimeHandshakeInterceptor.CHANNEL_ATTRIBUTE, channel);
        attributes.put(
                RealtimeHandshakeInterceptor.TICKET_EXPIRES_AT_ATTRIBUTE, Instant.now().plusSeconds(30));
        when(session.getAttributes()).thenReturn(attributes);
        when(session.getId()).thenReturn("ws-transport-error");
        when(session.isOpen()).thenReturn(true);
        List<String> sent = new CopyOnWriteArrayList<>();
        doAnswer(invocation -> {
            sent.add(((TextMessage) invocation.getArgument(0)).getPayload());
            return null;
        }).when(session).sendMessage(any(TextMessage.class));

        webSocketHandler.afterConnectionEstablished(session);
        assertThat(realtimeHub.subscriberCount(channel)).isEqualTo(1);
        assertThat(sent).hasSize(1);
        assertThat(JsonPath.<String>read(sent.getFirst(), "$.type")).isEqualTo("connected");

        webSocketHandler.handleTransportError(session, new IOException("transport failed"));
        assertThat(realtimeHub.subscriberCount(channel)).isZero();
        verify(session).close(CloseStatus.SERVER_ERROR);
        webSocketHandler.afterConnectionClosed(session, CloseStatus.SERVER_ERROR);
        realtimeHub.publish(new RealtimeSignal(channel, 1));
        assertThat(sent).hasSize(1);
    }

    private TicketResponse issueWorkspaceTicket(TestActor actor, long workspaceId) throws Exception {
        MvcResult result = mockMvc.perform(
                        post(WORKSPACES + "/" + workspaceId + "/changes/ticket").with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, Object> body = JsonPath.read(result.getResponse().getContentAsString(), "$");
        return new TicketResponse(
                (String) body.get("ticket"),
                Instant.parse((String) body.get("expiresAt")),
                (String) body.get("channel"));
    }

    private ConnectedSocket connect(String ticket) throws Exception {
        RecordingWebSocketListener listener = new RecordingWebSocketListener();
        URI uri = URI.create("ws://localhost:" + port + realtimePath(ticket));
        WebSocket socket = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build()
                .newWebSocketBuilder()
                .buildAsync(uri, listener)
                .get(5, TimeUnit.SECONDS);
        return new ConnectedSocket(socket, listener);
    }

    private WebSocketHandshakeException rejectedHandshake(String path) throws Exception {
        RecordingWebSocketListener listener = new RecordingWebSocketListener();
        URI uri = URI.create("ws://localhost:" + port + path);
        try {
            WebSocket socket = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build()
                    .newWebSocketBuilder()
                    .buildAsync(uri, listener)
                    .get(5, TimeUnit.SECONDS);
            socket.abort();
            throw new AssertionError("WebSocket handshake unexpectedly succeeded: " + path);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            while (cause instanceof CompletionException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            assertThat(cause).isInstanceOf(WebSocketHandshakeException.class);
            return (WebSocketHandshakeException) cause;
        }
    }

    private static String realtimePath(String ticket) {
        if (ticket == null) {
            return REALTIME_PATH;
        }
        return REALTIME_PATH + "?ticket=" + URLEncoder.encode(ticket, StandardCharsets.UTF_8);
    }

    private static void awaitMessages(RecordingWebSocketListener listener, int count) {
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(listener.messages()).hasSizeGreaterThanOrEqualTo(count));
    }

    private static HandshakeResult handshake(
            RealtimeHandshakeInterceptor interceptor, WebSocketHandler wsHandler, String requestPath)
            throws Exception {
        int queryStart = requestPath.indexOf('?');
        String path = queryStart < 0 ? requestPath : requestPath.substring(0, queryStart);
        String query = queryStart < 0 ? null : requestPath.substring(queryStart + 1);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        if (query != null) {
            request.setQueryString(query);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        Map<String, Object> attributes = new HashMap<>();
        boolean accepted = interceptor.beforeHandshake(
                new ServletServerHttpRequest(request),
                new ServletServerHttpResponse(response),
                wsHandler,
                attributes);
        return new HandshakeResult(accepted, response, Map.copyOf(attributes));
    }

    private TestActor createActor(String prefix, String... permissions) throws Exception {
        String subject = prefix + "-" + UUID.randomUUID();
        JwtRequestPostProcessor caller = auth(subject, permissions);
        MvcResult me = mockMvc.perform(get(ApiPaths.API_V1 + "/identity/me").with(caller))
                .andExpect(status().isOk())
                .andReturn();
        long userId = readLong(me.getResponse().getContentAsString(), "$.id");
        return new TestActor(caller, subject, userId);
    }

    private Workspace createProject(JwtRequestPostProcessor caller) throws Exception {
        MvcResult created = mockMvc.perform(post(PROJECTS)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Realtime WebSocket project\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String body = created.getResponse().getContentAsString();
        return new Workspace(readLong(body, "$.id"), readLong(body, "$.workspaceId"));
    }

    private void applyUpsert(JwtRequestPostProcessor caller, long workspaceId, String objectId) throws Exception {
        String operationId = "op-" + UUID.randomUUID();
        String body = "{\"operationId\":\"" + operationId + "\",\"mutations\":["
                + "{\"action\":\"UPSERT\",\"objectId\":\"" + objectId + "\","
                + "\"objectType\":\"TEXT\",\"content\":{\"title\":\"Node\","
                + "\"text\":\"hello\",\"x\":10,\"y\":20}}]}";
        mockMvc.perform(post(WORKSPACES + "/" + workspaceId + "/operations")
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    private String createZeroCostImageModel() {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Realtime WebSocket provider",
                "ws-image",
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Realtime WebSocket model",
                "IMAGE",
                new BigDecimal("0.0000"),
                true,
                now));
        return model.getModelCode();
    }

    private long submitGeneration(JwtRequestPostProcessor caller, String modelCode) throws Exception {
        String body = "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"Realtime WebSocket\","
                + "\"size\":\"1024x1024\",\"idempotencyKey\":\"ws-" + UUID.randomUUID() + "\"}";
        MvcResult created = mockMvc.perform(post(IMAGE_GENERATIONS)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(created.getResponse().getContentAsString(), "$.id");
    }

    private static long readLong(String body, String path) {
        Number value = JsonPath.read(body, path);
        return value.longValue();
    }

    private record TestActor(JwtRequestPostProcessor caller, String subject, long userId) {
    }

    private record Workspace(long id, long workspaceId) {
    }

    private record TicketResponse(String ticket, Instant expiresAt, String channel) {
    }

    private record ConnectedSocket(WebSocket socket, RecordingWebSocketListener listener) {
    }

    private record HandshakeResult(
            boolean accepted, MockHttpServletResponse response, Map<String, Object> attributes) {
    }

    private static final class RecordingWebSocketListener implements WebSocket.Listener {
        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final StringBuilder partialMessage = new StringBuilder();

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            partialMessage.append(data);
            if (last) {
                messages.add(partialMessage.toString());
                partialMessage.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        private List<String> messages() {
            return List.copyOf(messages);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        private void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}

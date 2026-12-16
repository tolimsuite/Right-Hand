package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.righthand.canvas.service.ApplyOperationCommand;
import com.righthand.canvas.service.CanvasMutation;
import com.righthand.canvas.service.CanvasObjectContent;
import com.righthand.canvas.service.CanvasService;
import com.righthand.canvas.service.MutationAction;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.realtime.RealtimeChannels;
import com.righthand.realtime.RealtimeClusterBroadcaster;
import com.righthand.realtime.RealtimeHub;
import com.righthand.realtime.RealtimePresenceConnection;
import com.righthand.realtime.RealtimePresenceService;
import com.righthand.realtime.RealtimeSignal;
import com.righthand.realtime.RealtimeSubscription;
import com.righthand.server.api.ApiPaths;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "right-hand.realtime.cluster-poll-ms=3600000",
            "right-hand.realtime.heartbeat-interval-ms=250",
            "right-hand.realtime.history-limit=2",
            "right-hand.realtime.presence-cleanup-interval-ms=3600000"
        })
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RealtimeClusterIntegrationTest {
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
    private RealtimeClusterBroadcaster broadcaster;

    @Autowired
    private RealtimePresenceService presenceService;

    @Autowired
    private CanvasService canvasService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @LocalServerPort
    private int port;

    @Test
    void committedCanvasOperationPersistsOutboxAndRollbackDoesNotWriteOutbox() throws Exception {
        TestActor actor = createActor("cluster-outbox", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        String channel = RealtimeChannels.workspace(workspace.workspaceId());
        LocalPrincipal principal = new LocalPrincipal(
                actor.userId(), TestJwt.ISSUER, actor.subject(), actor.subject(), "",
                Set.of(), Set.of("canvas:read", "canvas:write"));
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);

        transactions.executeWithoutResult(status -> {
            canvasService.applyOperation(
                    workspace.workspaceId(), upsertCommand("node-1", "Rolled back"), principal);
            status.setRollbackOnly();
        });
        assertThat(outboxCount(channel)).isZero();

        transactions.executeWithoutResult(status -> canvasService.applyOperation(
                workspace.workspaceId(), upsertCommand("node-1", "Committed"), principal));
        assertThat(outboxCount(channel)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select seq from rh_realtime_signal_outbox where channel = ?", Long.class, channel))
                .isEqualTo(1L);
    }

    @Test
    void afterCommitOutboxFailureDoesNotBreakTransactionOrLocalPublish() {
        String channel = "cluster-failure-" + "x".repeat(120);
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = realtimeHub.subscribe(channel, received::add);
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        try {
            transactions.executeWithoutResult(
                    status -> realtimeHub.publishAfterCommit(new RealtimeSignal(channel, 1)));
            assertThat(received).containsExactly(new RealtimeSignal(channel, 1));
            assertThat(outboxCount(channel)).isZero();
        } finally {
            subscription.close();
        }
    }

    @Test
    void afterCommitOutboxAppendIsIdempotentPerChannelAndSeq() {
        String channel = "cluster-idempotent-" + UUID.randomUUID();
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = realtimeHub.subscribe(channel, received::add);
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        try {
            transactions.executeWithoutResult(
                    status -> realtimeHub.publishAfterCommit(new RealtimeSignal(channel, 7)));
            transactions.executeWithoutResult(
                    status -> realtimeHub.publishAfterCommit(new RealtimeSignal(channel, 7)));
            assertThat(outboxCount(channel)).isEqualTo(1);
            assertThat(received).containsExactly(
                    new RealtimeSignal(channel, 7), new RealtimeSignal(channel, 7));
        } finally {
            subscription.close();
        }
    }

    @Test
    void pollBroadcastsExternallyInsertedOutboxRowsAndDoesNotDuplicateThem() {
        String channel = RealtimeChannels.workspace(900_000_000L + Math.abs(UUID.randomUUID().getLeastSignificantBits() % 100_000_000L));
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = realtimeHub.subscribe(channel, received::add);
        try {
            jdbcTemplate.update(
                    "insert into rh_realtime_signal_outbox (channel, seq, created_at) values (?, ?, CURRENT_TIMESTAMP)",
                    channel,
                    5L);

            broadcaster.pollOnce();
            assertThat(received).containsExactly(new RealtimeSignal(channel, 5L));

            broadcaster.pollOnce();
            assertThat(received).containsExactly(new RealtimeSignal(channel, 5L));
            assertThat(broadcaster.currentCursor()).isGreaterThanOrEqualTo(
                    jdbcTemplate.queryForObject("select max(id) from rh_realtime_signal_outbox", Long.class));
        } finally {
            subscription.close();
        }
    }

    @Test
    void websocketReplaysRecentHistoryInOrderThenDeliversLiveSignalsWithoutDuplicates() throws Exception {
        TestActor actor = createActor("cluster-history", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        long workspaceId = workspace.workspaceId();
        String channel = RealtimeChannels.workspace(workspaceId);
        applyUpsert(actor.caller(), workspaceId, "node-1");
        applyUpsert(actor.caller(), workspaceId, "node-2");
        applyUpsert(actor.caller(), workspaceId, "node-3");

        TicketResponse ticket = issueWorkspaceTicket(actor, workspaceId);
        ConnectedSocket connected = connect(ticket.ticket(), "0");
        try {
            awaitConnected(connected.listener(), channel, ticket.expiresAt());
            awaitSignalSeqs(connected.listener(), List.of(2L, 3L));

            applyUpsert(actor.caller(), workspaceId, "node-4");
            awaitSignalSeqs(connected.listener(), List.of(2L, 3L, 4L));

            broadcaster.pollOnce();
            assertThat(signalSeqs(connected.listener())).containsExactly(2L, 3L, 4L);
        } finally {
            close(connected.socket());
        }
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());
    }

    @Test
    void websocketReplaysFromAfterSeqAndOnlyLiveSignalsWithoutAfterSeq() throws Exception {
        TestActor actor = createActor("cluster-resume", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        long workspaceId = workspace.workspaceId();
        String channel = RealtimeChannels.workspace(workspaceId);
        applyUpsert(actor.caller(), workspaceId, "node-1");
        applyUpsert(actor.caller(), workspaceId, "node-2");

        TicketResponse liveOnlyTicket = issueWorkspaceTicket(actor, workspaceId);
        ConnectedSocket liveOnly = connect(liveOnlyTicket.ticket(), null);
        ConnectedSocket resumed = null;
        try {
            awaitConnected(liveOnly.listener(), channel, liveOnlyTicket.expiresAt());
            applyUpsert(actor.caller(), workspaceId, "node-3");
            awaitSignalSeqs(liveOnly.listener(), List.of(3L));

            TicketResponse resumedTicket = issueWorkspaceTicket(actor, workspaceId);
            resumed = connect(resumedTicket.ticket(), "1");
            awaitConnected(resumed.listener(), channel, resumedTicket.expiresAt());
            awaitSignalSeqs(resumed.listener(), List.of(2L, 3L));

            broadcaster.pollOnce();
            assertThat(signalSeqs(liveOnly.listener())).containsExactly(3L);
            assertThat(signalSeqs(resumed.listener())).containsExactly(2L, 3L);
        } finally {
            close(liveOnly.socket());
            if (resumed != null) {
                close(resumed.socket());
            }
        }
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(realtimeHub.subscriberCount(channel)).isZero());
    }

    @Test
    void handshakeRejectsInvalidAfterSeqValues() throws Exception {
        TestActor actor = createActor("cluster-after-seq", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        long workspaceId = workspace.workspaceId();

        TicketResponse negativeTicket = issueWorkspaceTicket(actor, workspaceId);
        assertThat(rejectedHandshake(realtimePath(negativeTicket.ticket(), "-1"))
                .getResponse().statusCode()).isEqualTo(400);

        TicketResponse malformedTicket = issueWorkspaceTicket(actor, workspaceId);
        assertThat(rejectedHandshake(realtimePath(malformedTicket.ticket(), "not-a-number"))
                .getResponse().statusCode()).isEqualTo(400);
    }

    @Test
    void websocketRegistersPresenceSendsHeartbeatsRefreshesOnMessageAndCleansUpOnDisconnect()
            throws Exception {
        TestActor actor = createActor("cluster-presence-ws", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        long workspaceId = workspace.workspaceId();
        String channel = RealtimeChannels.workspace(workspaceId);

        TicketResponse ticket = issueWorkspaceTicket(actor, workspaceId);
        ConnectedSocket connected = connect(ticket.ticket(), "0");
        try {
            awaitConnected(connected.listener(), channel, ticket.expiresAt());
            await().atMost(Duration.ofSeconds(10))
                    .untilAsserted(() -> assertThat(presenceCount(channel)).isEqualTo(1));

            MvcResult presenceResult = mockMvc.perform(
                            get(WORKSPACES + "/" + workspaceId + "/presence").with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.channel").value(channel))
                    .andExpect(jsonPath("$.connectionCount").value(1))
                    .andReturn();
            Map<String, Object> presenceBody = JsonPath.read(
                    presenceResult.getResponse().getContentAsString(), "$");
            assertThat(presenceBody).containsOnlyKeys("channel", "connectionCount", "connections");
            List<Map<String, Object>> connections =
                    JsonPath.read(presenceResult.getResponse().getContentAsString(), "$.connections");
            assertThat(connections).hasSize(1);
            Map<String, Object> connection = connections.getFirst();
            assertThat(connection).containsOnlyKeys(
                    "connectionId", "instanceId", "connectedAt", "lastHeartbeatAt", "expiresAt");
            assertThat(connection.get("instanceId")).isEqualTo(presenceService.instanceId());
            String connectionId = (String) connection.get("connectionId");
            PresenceRow row = presenceRow(connectionId);
            assertThat(row.channel()).isEqualTo(channel);
            assertThat(row.instanceId()).isEqualTo(presenceService.instanceId());
            assertThat(row.expiresAt()).isAfter(row.lastHeartbeatAt());

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                List<Map<String, Object>> heartbeats = frames(connected.listener()).stream()
                        .filter(frame -> "heartbeat".equals(frame.get("type")))
                        .toList();
                assertThat(heartbeats).isNotEmpty();
                Map<String, Object> heartbeat = heartbeats.getFirst();
                assertThat(heartbeat).containsOnlyKeys("type", "at");
                assertThat(Instant.parse((String) heartbeat.get("at"))).isNotNull();
            });

            Instant heartbeatBeforeMessage = presenceRow(connectionId).lastHeartbeatAt();
            connected.socket().sendText("client-ping", true).get(5, TimeUnit.SECONDS);
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                    assertThat(presenceRow(connectionId).lastHeartbeatAt())
                            .isAfter(heartbeatBeforeMessage));

            applyUpsert(actor.caller(), workspaceId, "node-1");
            awaitSignalSeqs(connected.listener(), List.of(1L));
        } finally {
            close(connected.socket());
        }
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(realtimeHub.subscriberCount(channel)).isZero();
            assertThat(presenceCount(channel)).isZero();
        });
        mockMvc.perform(get(WORKSPACES + "/" + workspaceId + "/presence").with(actor.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connectionCount").value(0))
                .andExpect(jsonPath("$.connections").isEmpty());
    }

    @Test
    void presenceEndpointReportsConnectionsAcrossInstancesAndExcludesExpiredRows() throws Exception {
        TestActor actor = createActor("cluster-presence-query", CANVAS_PERMISSIONS);
        Workspace workspace = createProject(actor.caller());
        String channel = RealtimeChannels.workspace(workspace.workspaceId());
        Instant now = Instant.now();
        insertPresence(
                "conn-a-" + UUID.randomUUID(), channel, "instance-a",
                now.minusSeconds(30), now.minusSeconds(5), now.plusSeconds(40));
        insertPresence(
                "conn-b-" + UUID.randomUUID(), channel, "instance-b",
                now.minusSeconds(20), now.minusSeconds(4), now.plusSeconds(41));
        insertPresence(
                "conn-expired-" + UUID.randomUUID(), channel, "instance-c",
                now.minusSeconds(60), now.minusSeconds(50), now.minusSeconds(1));
        try {
            MvcResult result = mockMvc.perform(
                            get(WORKSPACES + "/" + workspace.workspaceId() + "/presence")
                                    .with(actor.caller()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.channel").value(channel))
                    .andExpect(jsonPath("$.connectionCount").value(2))
                    .andReturn();
            Map<String, Object> body = JsonPath.read(
                    result.getResponse().getContentAsString(), "$");
            assertThat(body).containsOnlyKeys("channel", "connectionCount", "connections");
            List<Map<String, Object>> connections =
                    JsonPath.read(result.getResponse().getContentAsString(), "$.connections");
            assertThat(connections).hasSize(2);
            assertThat(connections.stream().map(item -> item.get("instanceId")).toList())
                    .containsExactly("instance-a", "instance-b");
            assertThat(connections).allSatisfy(item -> assertThat(item).containsOnlyKeys(
                    "connectionId", "instanceId", "connectedAt", "lastHeartbeatAt", "expiresAt"));

            assertThat(presenceService.purgeExpired()).isGreaterThanOrEqualTo(1);
            assertThat(presenceCount(channel)).isEqualTo(2);
        } finally {
            jdbcTemplate.update("delete from rh_realtime_presence where channel = ?", channel);
        }
    }

    @Test
    void presenceQueryEndpointsEnforceAuthorizationOwnershipAndResourceExistence() throws Exception {
        TestActor owner = createActor("cluster-presence-owner", OWNER_PERMISSIONS);
        Workspace workspace = createProject(owner.caller());
        long taskId = submitGeneration(owner.caller(), createZeroCostImageModel());
        TestActor foreign = createActor("cluster-presence-foreign", "canvas:read", "generation:read");
        TestActor canvasOnly = createActor("cluster-presence-canvas-only", "canvas:read");
        TestActor generationOnly = createActor("cluster-presence-generation-only", "generation:read");
        String workspacePath = WORKSPACES + "/" + workspace.workspaceId() + "/presence";
        String generationPath = IMAGE_GENERATIONS + "/" + taskId + "/presence";

        mockMvc.perform(get(workspacePath))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get(generationPath))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get(workspacePath).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channel").value(RealtimeChannels.workspace(workspace.workspaceId())))
                .andExpect(jsonPath("$.connectionCount").value(0));
        mockMvc.perform(get(workspacePath).with(generationOnly.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(workspacePath).with(canvasOnly.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));
        mockMvc.perform(get(generationPath).with(canvasOnly.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get(workspacePath).with(foreign.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("WORKSPACE_ACCESS_DENIED"));
        mockMvc.perform(get(generationPath).with(foreign.caller()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("GENERATION_ACCESS_DENIED"));
        mockMvc.perform(get(WORKSPACES + "/" + Long.MAX_VALUE + "/presence").with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WORKSPACE_NOT_FOUND"));
        mockMvc.perform(get(IMAGE_GENERATIONS + "/" + Long.MAX_VALUE + "/presence").with(owner.caller()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GENERATION_TASK_NOT_FOUND"));
        mockMvc.perform(get(generationPath).with(owner.caller()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channel").value(RealtimeChannels.imageGeneration(taskId)))
                .andExpect(jsonPath("$.connectionCount").value(0));
    }

    @Test
    void presenceServiceHeartbeatRefreshesExpiryAndPurgeRemovesOnlyExpiredRows() {
        String channel = "presence-manual-" + UUID.randomUUID();
        String connectionId = "conn-" + UUID.randomUUID();
        String activeConnectionId = "conn-active-" + UUID.randomUUID();
        try {
            RealtimePresenceConnection registered = presenceService.register(connectionId, channel);
            assertThat(registered.channel()).isEqualTo(channel);
            assertThat(registered.instanceId()).isEqualTo(presenceService.instanceId());
            assertThat(registered.expiresAt()).isAfter(registered.lastHeartbeatAt());

            Instant stale = Instant.now().minusSeconds(120);
            jdbcTemplate.update(
                    "update rh_realtime_presence set last_heartbeat_at = ?, expires_at = ? where connection_id = ?",
                    Timestamp.from(stale), Timestamp.from(stale), connectionId);
            Instant refreshedAt = presenceService.heartbeat(connectionId, channel);
            PresenceRow refreshed = presenceRow(connectionId);
            assertThat(refreshed.lastHeartbeatAt()).isEqualTo(refreshedAt);
            assertThat(refreshed.expiresAt()).isAfter(refreshedAt);
            assertThat(presenceService.activeConnections(channel))
                    .extracting(RealtimePresenceConnection::connectionId)
                    .containsExactly(connectionId);

            presenceService.register(activeConnectionId, channel);
            jdbcTemplate.update(
                    "update rh_realtime_presence set expires_at = ? where connection_id = ?",
                    Timestamp.from(Instant.now().minusSeconds(1)), connectionId);
            assertThat(presenceService.purgeExpired()).isGreaterThanOrEqualTo(1);
            assertThat(presenceService.activeConnections(channel))
                    .extracting(RealtimePresenceConnection::connectionId)
                    .containsExactly(activeConnectionId);

            presenceService.remove(activeConnectionId);
            assertThat(presenceService.activeConnections(channel)).isEmpty();
        } finally {
            jdbcTemplate.update("delete from rh_realtime_presence where channel = ?", channel);
        }
    }

    private int outboxCount(String channel) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_realtime_signal_outbox where channel = ?", Integer.class, channel);
        return count == null ? 0 : count;
    }

    private int presenceCount(String channel) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from rh_realtime_presence where channel = ?", Integer.class, channel);
        return count == null ? 0 : count;
    }

    private PresenceRow presenceRow(String connectionId) {
        return jdbcTemplate.queryForObject(
                "select connection_id, channel, instance_id, connected_at, last_heartbeat_at,"
                        + " expires_at from rh_realtime_presence where connection_id = ?",
                (rs, rowNum) -> new PresenceRow(
                        rs.getString("connection_id"),
                        rs.getString("channel"),
                        rs.getString("instance_id"),
                        rs.getTimestamp("connected_at").toInstant(),
                        rs.getTimestamp("last_heartbeat_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant()),
                connectionId);
    }

    private void insertPresence(
            String connectionId,
            String channel,
            String instanceId,
            Instant connectedAt,
            Instant lastHeartbeatAt,
            Instant expiresAt) {
        jdbcTemplate.update(
                "insert into rh_realtime_presence (connection_id, channel, instance_id, connected_at,"
                        + " last_heartbeat_at, expires_at) values (?, ?, ?, ?, ?, ?)",
                connectionId,
                channel,
                instanceId,
                Timestamp.from(connectedAt),
                Timestamp.from(lastHeartbeatAt),
                Timestamp.from(expiresAt));
    }

    private TicketResponse issueWorkspaceTicket(TestActor actor, long workspaceId) throws Exception {
        MvcResult result = mockMvc.perform(post(WORKSPACES + "/" + workspaceId + "/changes/ticket")
                        .with(actor.caller()))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, Object> body = JsonPath.read(result.getResponse().getContentAsString(), "$");
        return new TicketResponse(
                (String) body.get("ticket"),
                Instant.parse((String) body.get("expiresAt")),
                (String) body.get("channel"));
    }

    private ConnectedSocket connect(String ticket, String afterSeq) throws Exception {
        RecordingWebSocketListener listener = new RecordingWebSocketListener();
        URI uri = URI.create("ws://localhost:" + port + realtimePath(ticket, afterSeq));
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
            assertThat(cause).isInstanceOf(WebSocketHandshakeException.class);
            return (WebSocketHandshakeException) cause;
        }
    }

    private static String realtimePath(String ticket, String afterSeq) {
        String path = REALTIME_PATH + "?ticket=" + URLEncoder.encode(ticket, StandardCharsets.UTF_8);
        if (afterSeq == null) {
            return path;
        }
        return path + "&afterSeq=" + URLEncoder.encode(afterSeq, StandardCharsets.UTF_8);
    }

    private static void close(WebSocket socket) throws Exception {
        socket.sendClose(WebSocket.NORMAL_CLOSURE, "test complete").get(5, TimeUnit.SECONDS);
    }

    private static List<Map<String, Object>> frames(RecordingWebSocketListener listener) {
        return listener.messages().stream()
                .map(message -> JsonPath.<Map<String, Object>>read(message, "$"))
                .toList();
    }

    private static List<Long> signalSeqs(RecordingWebSocketListener listener) {
        return frames(listener).stream()
                .filter(frame -> "signal".equals(frame.get("type")))
                .map(frame -> ((Number) frame.get("seq")).longValue())
                .toList();
    }

    private static void awaitConnected(
            RecordingWebSocketListener listener, String channel, Instant expiresAt) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            List<Map<String, Object>> frames = frames(listener);
            assertThat(frames).isNotEmpty();
            Map<String, Object> connected = frames.getFirst();
            assertThat(connected).containsOnlyKeys("type", "channel", "expiresAt");
            assertThat(connected.get("type")).isEqualTo("connected");
            assertThat(connected.get("channel")).isEqualTo(channel);
            assertThat(Instant.parse((String) connected.get("expiresAt"))).isEqualTo(expiresAt);
        });
    }

    private static void awaitSignalSeqs(RecordingWebSocketListener listener, List<Long> expected) {
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(signalSeqs(listener)).containsExactlyElementsOf(expected));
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
                        .content("{\"name\":\"Realtime cluster project\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String body = created.getResponse().getContentAsString();
        return new Workspace(readLong(body, "$.id"), readLong(body, "$.workspaceId"));
    }

    private String applyUpsert(JwtRequestPostProcessor caller, long workspaceId, String objectId)
            throws Exception {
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
        return operationId;
    }

    private String createZeroCostImageModel() {
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString().replace("-", "");
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "provider-" + suffix,
                "Realtime cluster provider",
                "cluster-image",
                "http://provider.invalid",
                null,
                true,
                now));
        AiModelEntity model = modelRepository.save(new AiModelEntity(
                provider.getId(),
                "model-" + suffix,
                "Realtime cluster model",
                "IMAGE",
                new BigDecimal("0.0000"),
                true,
                now));
        return model.getModelCode();
    }

    private long submitGeneration(JwtRequestPostProcessor caller, String modelCode) throws Exception {
        String body = "{\"modelCode\":\"" + modelCode + "\",\"prompt\":\"Realtime cluster\","
                + "\"size\":\"1024x1024\",\"idempotencyKey\":\"cluster-" + UUID.randomUUID() + "\"}";
        MvcResult created = mockMvc.perform(post(IMAGE_GENERATIONS)
                        .with(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readLong(created.getResponse().getContentAsString(), "$.id");
    }

    private static ApplyOperationCommand upsertCommand(String objectId, String title) {
        return new ApplyOperationCommand("op-" + UUID.randomUUID(), List.of(new CanvasMutation(
                MutationAction.UPSERT,
                objectId,
                "TEXT",
                new CanvasObjectContent(title, "hello", null, null, new BigDecimal("10"),
                        new BigDecimal("20"), null, null))));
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

    private record PresenceRow(
            String connectionId,
            String channel,
            String instanceId,
            Instant connectedAt,
            Instant lastHeartbeatAt,
            Instant expiresAt) {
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
}

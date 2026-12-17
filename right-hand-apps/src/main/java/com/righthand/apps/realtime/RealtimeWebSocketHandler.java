package com.righthand.apps.realtime;

import com.righthand.realtime.service.hub.RealtimeHub;
import com.righthand.realtime.service.presence.RealtimePresenceService;
import com.righthand.realtime.service.hub.RealtimeSignal;
import com.righthand.realtime.service.outbox.RealtimeSignalOutbox;
import com.righthand.realtime.service.hub.RealtimeSubscription;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.ObjectMapper;

@Component
public class RealtimeWebSocketHandler extends TextWebSocketHandler {
    static final String CONNECTION_ATTRIBUTE = RealtimeWebSocketHandler.class.getName() + ".connection";
    private static final Logger LOG = LoggerFactory.getLogger(RealtimeWebSocketHandler.class);

    private final RealtimeHub realtimeHub;
    private final ObjectMapper objectMapper;
    private final RealtimeSignalOutbox outbox;
    private final RealtimePresenceService presenceService;
    private final int historyLimit;
    private final long heartbeatIntervalMs;
    private final ScheduledExecutorService heartbeatExecutor;
    private final Map<String, Connection> openConnections = new ConcurrentHashMap<>();

    public RealtimeWebSocketHandler(RealtimeHub realtimeHub, ObjectMapper objectMapper) {
        this(realtimeHub, objectMapper, null, null, 200, 15_000);
    }

    @Autowired
    public RealtimeWebSocketHandler(
            RealtimeHub realtimeHub,
            ObjectMapper objectMapper,
            RealtimeSignalOutbox outbox,
            RealtimePresenceService presenceService,
            @Value("${right-hand.realtime.history-limit:200}") int historyLimit,
            @Value("${right-hand.realtime.heartbeat-interval-ms:15000}") long heartbeatIntervalMs) {
        if (historyLimit < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.history-limit must be positive: " + historyLimit);
        }
        if (heartbeatIntervalMs < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.heartbeat-interval-ms must be positive: " + heartbeatIntervalMs);
        }
        this.realtimeHub = realtimeHub;
        this.objectMapper = objectMapper;
        this.outbox = outbox;
        this.presenceService = presenceService;
        this.historyLimit = historyLimit;
        this.heartbeatIntervalMs = heartbeatIntervalMs;
        this.heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "realtime-ws-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
    }

    @PreDestroy
    void shutdown() {
        heartbeatExecutor.shutdownNow();
        for (Connection connection : List.copyOf(openConnections.values())) {
            connection.close();
        }
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Connection connection = new Connection(
                session, channel(session), ticketExpiresAt(session), afterSeq(session));
        session.getAttributes().put(CONNECTION_ATTRIBUTE, connection);
        connection.open();
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Connection connection = connection(session);
        if (connection != null) {
            connection.refreshPresence();
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Connection connection = connection(session);
        if (connection != null) {
            connection.close();
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        LOG.debug("Realtime WebSocket transport error sessionId={}", session.getId(), exception);
        Connection connection = connection(session);
        if (connection != null) {
            connection.close();
        }
        if (session.isOpen()) {
            session.close(CloseStatus.SERVER_ERROR);
        }
    }

    private static String channel(WebSocketSession session) {
        Object attribute = session.getAttributes().get(RealtimeHandshakeInterceptor.CHANNEL_ATTRIBUTE);
        if (attribute instanceof String channel) {
            return channel;
        }
        throw new IllegalStateException(
                "Realtime WebSocket session has no bound channel: sessionId=" + session.getId());
    }

    private static Instant ticketExpiresAt(WebSocketSession session) {
        Object attribute = session.getAttributes().get(RealtimeHandshakeInterceptor.TICKET_EXPIRES_AT_ATTRIBUTE);
        if (attribute instanceof Instant expiresAt) {
            return expiresAt;
        }
        throw new IllegalStateException(
                "Realtime WebSocket session has no ticket expiry: sessionId=" + session.getId());
    }

    private static Long afterSeq(WebSocketSession session) {
        Object attribute = session.getAttributes().get(RealtimeHandshakeInterceptor.AFTER_SEQ_ATTRIBUTE);
        return attribute instanceof Long value ? value : null;
    }

    private static Connection connection(WebSocketSession session) {
        Object attribute = session.getAttributes().get(CONNECTION_ATTRIBUTE);
        return attribute instanceof Connection connection ? connection : null;
    }

    private final class Connection {
        private final String connectionId = UUID.randomUUID().toString();
        private final WebSocketSession session;
        private final String channel;
        private final Instant ticketExpiresAt;
        private final Long afterSeq;
        private final Object sendMonitor = new Object();
        private RealtimeSubscription subscription;
        private ScheduledFuture<?> heartbeatTask;
        private long lastSentSeq;
        private boolean closed;

        private Connection(
                WebSocketSession session, String channel, Instant ticketExpiresAt, Long afterSeq) {
            this.session = session;
            this.channel = channel;
            this.ticketExpiresAt = ticketExpiresAt;
            this.afterSeq = afterSeq;
            this.lastSentSeq = afterSeq == null ? 0 : afterSeq;
        }

        private void open() throws IOException {
            synchronized (sendMonitor) {
                try {
                    subscription = realtimeHub.subscribe(channel, this::onSignal);
                    if (presenceService != null) {
                        presenceService.register(connectionId, channel);
                    }
                    send(new ConnectedMessage("connected", channel, ticketExpiresAt));
                    replayHistory();
                    openConnections.put(connectionId, this);
                    if (presenceService != null) {
                        heartbeatTask = heartbeatExecutor.scheduleWithFixedDelay(
                                this::sendHeartbeat,
                                heartbeatIntervalMs,
                                heartbeatIntervalMs,
                                TimeUnit.MILLISECONDS);
                    }
                } catch (IOException | RuntimeException exception) {
                    cleanupLocked();
                    throw exception;
                }
            }
        }

        private void replayHistory() throws IOException {
            if (afterSeq == null || outbox == null) {
                return;
            }
            List<RealtimeSignal> history = outbox.readHistory(channel, afterSeq, historyLimit);
            for (RealtimeSignal signal : history) {
                if (signal.seq() <= lastSentSeq) {
                    continue;
                }
                send(new SignalMessage("signal", channel, signal.seq()));
                lastSentSeq = signal.seq();
            }
        }

        private void onSignal(RealtimeSignal signal) {
            Throwable failure = null;
            synchronized (sendMonitor) {
                if (closed) {
                    return;
                }
                if (signal.seq() <= lastSentSeq) {
                    return;
                }
                try {
                    send(new SignalMessage("signal", channel, signal.seq()));
                    lastSentSeq = signal.seq();
                } catch (IOException | RuntimeException exception) {
                    // Delivery failures stay scoped to this connection so other subscribers still receive the signal.
                    cleanupLocked();
                    failure = exception;
                }
            }
            if (failure != null) {
                LOG.debug("Realtime signal delivery failed sessionId={} channel={}",
                        session.getId(), channel, failure);
                closeSession();
            }
        }

        private void sendHeartbeat() {
            Throwable failure = null;
            synchronized (sendMonitor) {
                if (closed) {
                    return;
                }
                try {
                    Instant at = presenceService.heartbeat(connectionId, channel);
                    send(new HeartbeatMessage("heartbeat", at));
                } catch (IOException | RuntimeException exception) {
                    cleanupLocked();
                    failure = exception;
                }
            }
            if (failure != null) {
                LOG.debug("Realtime heartbeat failed sessionId={} channel={}",
                        session.getId(), channel, failure);
                closeSession();
            }
        }

        private void refreshPresence() {
            synchronized (sendMonitor) {
                if (closed || presenceService == null) {
                    return;
                }
                try {
                    presenceService.heartbeat(connectionId, channel);
                } catch (RuntimeException exception) {
                    LOG.warn("Realtime presence refresh failed sessionId={} channel={}",
                            session.getId(), channel, exception);
                }
            }
        }

        private void send(Object message) throws IOException {
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(message)));
        }

        private void close() {
            synchronized (sendMonitor) {
                cleanupLocked();
            }
        }

        private void cleanupLocked() {
            if (closed) {
                return;
            }
            closed = true;
            if (subscription != null) {
                subscription.close();
            }
            if (heartbeatTask != null) {
                heartbeatTask.cancel(false);
                heartbeatTask = null;
            }
            openConnections.remove(connectionId, this);
            if (presenceService != null) {
                try {
                    presenceService.remove(connectionId);
                } catch (RuntimeException exception) {
                    LOG.warn("Realtime presence removal failed sessionId={} channel={}",
                            session.getId(), channel, exception);
                }
            }
        }

        private void closeSession() {
            try {
                session.close(CloseStatus.SESSION_NOT_RELIABLE);
            } catch (IOException exception) {
                LOG.debug("Realtime WebSocket close failed sessionId={}", session.getId(), exception);
            }
        }
    }

    record ConnectedMessage(String type, String channel, Instant expiresAt) {
    }

    record SignalMessage(String type, String channel, long seq) {
    }

    record HeartbeatMessage(String type, Instant at) {
    }
}

package com.righthand.realtime.service.presence;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class RealtimePresenceService {
    private static final Logger LOG = LoggerFactory.getLogger(RealtimePresenceService.class);
    private static final String TABLE = "rh_realtime_presence";
    private static final int MAX_IDENTIFIER_LENGTH = 128;
    private static final String INSERT_SQL = "insert into " + TABLE
            + " (connection_id, channel, instance_id, connected_at, last_heartbeat_at, expires_at)"
            + " values (?, ?, ?, ?, ?, ?)";
    private static final RowMapper<RealtimePresenceConnection> ROW_MAPPER = (rs, rowNum) ->
            new RealtimePresenceConnection(
                    rs.getString("connection_id"),
                    rs.getString("channel"),
                    rs.getString("instance_id"),
                    rs.getTimestamp("connected_at").toInstant(),
                    rs.getTimestamp("last_heartbeat_at").toInstant(),
                    rs.getTimestamp("expires_at").toInstant());

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;
    private final long ttlMs;
    private final String instanceId;

    public RealtimePresenceService(
            JdbcTemplate jdbcTemplate,
            Clock clock,
            @Value("${right-hand.realtime.presence-ttl-ms:45000}") long ttlMs,
            @Value("${right-hand.realtime.instance-id:}") String configuredInstanceId) {
        if (ttlMs < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.presence-ttl-ms must be positive: " + ttlMs);
        }
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
        this.ttlMs = ttlMs;
        this.instanceId = resolveInstanceId(configuredInstanceId);
    }

    public String instanceId() {
        return instanceId;
    }

    public RealtimePresenceConnection register(String connectionId, String channel) {
        validateIdentifier(connectionId, "connectionId");
        validateIdentifier(channel, "channel");
        Instant now = clock.instant();
        Instant expiresAt = now.plusMillis(ttlMs);
        insert(connectionId, channel, now, now, expiresAt);
        return new RealtimePresenceConnection(
                connectionId, channel, instanceId, now, now, expiresAt);
    }

    public Instant heartbeat(String connectionId, String channel) {
        validateIdentifier(connectionId, "connectionId");
        validateIdentifier(channel, "channel");
        Instant now = clock.instant();
        Instant expiresAt = now.plusMillis(ttlMs);
        int updated = updateHeartbeat(connectionId, now, expiresAt);
        if (updated == 0) {
            try {
                insert(connectionId, channel, now, now, expiresAt);
            } catch (DuplicateKeyException exception) {
                updateHeartbeat(connectionId, now, expiresAt);
            }
        }
        return now;
    }

    public void remove(String connectionId) {
        validateIdentifier(connectionId, "connectionId");
        jdbcTemplate.update("delete from " + TABLE + " where connection_id = ?", connectionId);
    }

    public int purgeExpired() {
        return jdbcTemplate.update(
                "delete from " + TABLE + " where expires_at < ?", Timestamp.from(clock.instant()));
    }

    @Scheduled(
            fixedDelayString = "${right-hand.realtime.presence-cleanup-interval-ms:30000}",
            initialDelayString = "${right-hand.realtime.presence-cleanup-interval-ms:30000}")
    public void scheduledPurgeExpired() {
        int removed = purgeExpired();
        if (removed > 0) {
            LOG.info("Realtime presence cleanup completed removedConnections={}", removed);
        }
    }

    public List<RealtimePresenceConnection> activeConnections(String channel) {
        validateIdentifier(channel, "channel");
        return jdbcTemplate.query(
                "select connection_id, channel, instance_id, connected_at, last_heartbeat_at,"
                        + " expires_at from " + TABLE
                        + " where channel = ? and expires_at > ? order by connected_at asc, id asc",
                ROW_MAPPER,
                channel,
                Timestamp.from(clock.instant()));
    }

    private void insert(String connectionId, String channel, Instant connectedAt,
            Instant lastHeartbeatAt, Instant expiresAt) {
        jdbcTemplate.update(
                INSERT_SQL,
                connectionId,
                channel,
                instanceId,
                Timestamp.from(connectedAt),
                Timestamp.from(lastHeartbeatAt),
                Timestamp.from(expiresAt));
    }

    private int updateHeartbeat(String connectionId, Instant lastHeartbeatAt, Instant expiresAt) {
        return jdbcTemplate.update(
                "update " + TABLE
                        + " set last_heartbeat_at = ?, expires_at = ? where connection_id = ?",
                Timestamp.from(lastHeartbeatAt),
                Timestamp.from(expiresAt),
                connectionId);
    }

    private static void validateIdentifier(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        if (value.length() > MAX_IDENTIFIER_LENGTH) {
            throw new IllegalArgumentException(
                    name + " must not exceed " + MAX_IDENTIFIER_LENGTH + " characters: " + value.length());
        }
    }

    private static String resolveInstanceId(String configuredInstanceId) {
        if (configuredInstanceId != null && !configuredInstanceId.isBlank()) {
            String trimmed = configuredInstanceId.trim();
            validateIdentifier(trimmed, "instance-id");
            return trimmed;
        }
        String host;
        try {
            host = InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException exception) {
            host = "unknown-host";
        }
        if (host.length() > 100) {
            host = host.substring(0, 100);
        }
        return host + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}

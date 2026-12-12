package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcEditLeaseRepository implements CanvasEditLeaseRepository {

    private static final String COLUMNS = "canvas_id, node_id, holder, token, expires_at";

    private final JdbcClient jdbc;

    public JdbcEditLeaseRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public Optional<LeaseRecord> find(Id canvasId, Id nodeId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(nodeId, "nodeId");
        return jdbc.sql("select " + COLUMNS + " from canvas_edit_leases"
                        + " where canvas_id = :canvasId and node_id = :nodeId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("nodeId", UUID.fromString(nodeId.value()))
                .query((resultSet, rowNumber) -> mapLease(resultSet))
                .optional();
    }

    @Override
    public Optional<LeaseRecord> findByToken(String token) {
        Validate.notBlank(token, "token");
        return jdbc.sql("select " + COLUMNS + " from canvas_edit_leases where token = :token")
                .param("token", token)
                .query((resultSet, rowNumber) -> mapLease(resultSet))
                .optional();
    }

    @Override
    public List<LeaseRecord> findByCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("select " + COLUMNS + " from canvas_edit_leases"
                        + " where canvas_id = :canvasId order by node_id")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query((resultSet, rowNumber) -> mapLease(resultSet))
                .list();
    }

    @Override
    public void save(LeaseRecord lease) {
        Validate.notNull(lease, "lease");
        jdbc.sql("""
                        insert into canvas_edit_leases (canvas_id, node_id, holder, token, expires_at)
                        values (:canvasId, :nodeId, :holder, :token, :expiresAt)
                        on conflict (canvas_id, node_id) do update
                        set holder = excluded.holder, token = excluded.token, expires_at = excluded.expires_at
                        """)
                .param("canvasId", UUID.fromString(lease.canvasId().value()))
                .param("nodeId", UUID.fromString(lease.nodeId().value()))
                .param("holder", lease.holder())
                .param("token", lease.token())
                .param("expiresAt", lease.expiresAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void delete(Id canvasId, Id nodeId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(nodeId, "nodeId");
        jdbc.sql("delete from canvas_edit_leases where canvas_id = :canvasId and node_id = :nodeId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("nodeId", UUID.fromString(nodeId.value()))
                .update();
    }

    @Override
    public boolean tryGrant(LeaseRecord lease, Instant now) {
        Validate.notNull(lease, "lease");
        Validate.notNull(now, "now");
        int written = jdbc.sql("""
                        insert into canvas_edit_leases (canvas_id, node_id, holder, token, expires_at)
                        values (:canvasId, :nodeId, :holder, :token, :expiresAt)
                        on conflict (canvas_id, node_id) do update
                        set holder = excluded.holder, token = excluded.token, expires_at = excluded.expires_at
                        where canvas_edit_leases.holder = excluded.holder
                           or canvas_edit_leases.expires_at <= :now
                        """)
                .param("canvasId", UUID.fromString(lease.canvasId().value()))
                .param("nodeId", UUID.fromString(lease.nodeId().value()))
                .param("holder", lease.holder())
                .param("token", lease.token())
                .param("expiresAt", lease.expiresAt().atOffset(ZoneOffset.UTC))
                .param("now", now.atOffset(ZoneOffset.UTC))
                .update();
        return written > 0;
    }

    @Override
    public boolean tryRenew(LeaseRecord lease, Instant now) {
        Validate.notNull(lease, "lease");
        Validate.notNull(now, "now");
        int written = jdbc.sql("""
                        update canvas_edit_leases set expires_at = :expiresAt
                        where canvas_id = :canvasId and node_id = :nodeId and holder = :holder and token = :token
                          and expires_at > :now
                        """)
                .param("canvasId", UUID.fromString(lease.canvasId().value()))
                .param("nodeId", UUID.fromString(lease.nodeId().value()))
                .param("holder", lease.holder())
                .param("token", lease.token())
                .param("expiresAt", lease.expiresAt().atOffset(ZoneOffset.UTC))
                .param("now", now.atOffset(ZoneOffset.UTC))
                .update();
        return written > 0;
    }

    @Override
    public boolean tryRelease(Id canvasId, Id nodeId, String holder, String token) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(nodeId, "nodeId");
        Validate.notBlank(holder, "holder");
        Validate.notBlank(token, "token");
        int deleted = jdbc.sql("""
                        delete from canvas_edit_leases
                        where canvas_id = :canvasId and node_id = :nodeId and holder = :holder and token = :token
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("nodeId", UUID.fromString(nodeId.value()))
                .param("holder", holder)
                .param("token", token)
                .update();
        return deleted > 0;
    }

    static LeaseRecord mapLease(ResultSet resultSet) throws SQLException {
        return new LeaseRecord(
                Id.of(resultSet.getString("canvas_id")),
                Id.of(resultSet.getString("node_id")),
                resultSet.getString("holder"),
                resultSet.getString("token"),
                resultSet.getObject("expires_at", OffsetDateTime.class).toInstant());
    }
}

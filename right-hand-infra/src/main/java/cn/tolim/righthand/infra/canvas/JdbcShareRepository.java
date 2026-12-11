package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.domain.canvas.CanvasShareField;
import cn.tolim.righthand.domain.canvas.ShareRepository;
import org.springframework.jdbc.core.SqlTypeValue;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class JdbcShareRepository implements ShareRepository {

    private static final String COLUMNS = "share_id, canvas_id, token, created_at, expires_at, fields";

    private final JdbcClient jdbc;

    public JdbcShareRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void save(CanvasShare share) {
        Validate.notNull(share, "share");
        jdbc.sql("""
                        insert into canvas_shares (share_id, canvas_id, token, created_at, expires_at, fields)
                        values (:shareId, :canvasId, :token, :createdAt, :expiresAt, :fields)
                        """)
                .param("shareId", UUID.fromString(share.shareId().value()))
                .param("canvasId", UUID.fromString(share.canvasId().value()))
                .param("token", share.token())
                .param("createdAt", share.createdAt().atOffset(ZoneOffset.UTC))
                .param("expiresAt", share.expiresAt() == null
                        ? null
                        : share.expiresAt().atOffset(ZoneOffset.UTC))
                .param("fields", textArray(share.fields()))
                .update();
    }

    @Override
    public Optional<CanvasShare> findByToken(String token) {
        Validate.notBlank(token, "token");
        return jdbc.sql("select " + COLUMNS + " from canvas_shares where token = :token")
                .param("token", token)
                .query((resultSet, rowNumber) -> mapShare(resultSet))
                .optional();
    }

    @Override
    public List<CanvasShare> findByCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("select " + COLUMNS + " from canvas_shares where canvas_id = :canvasId"
                        + " order by created_at desc, share_id desc")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query((resultSet, rowNumber) -> mapShare(resultSet))
                .list();
    }

    @Override
    public boolean revoke(Id shareId) {
        Validate.notNull(shareId, "shareId");
        return jdbc.sql("delete from canvas_shares where share_id = :shareId")
                .param("shareId", UUID.fromString(shareId.value()))
                .update() > 0;
    }

    static CanvasShare mapShare(ResultSet resultSet) throws SQLException {
        OffsetDateTime expiresAt = resultSet.getObject("expires_at", OffsetDateTime.class);
        return new CanvasShare(
                Id.of(resultSet.getString("share_id")),
                Id.of(resultSet.getString("canvas_id")),
                resultSet.getString("token"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                expiresAt == null ? null : expiresAt.toInstant(),
                fieldsOf(resultSet));
    }

    private static Set<CanvasShareField> fieldsOf(ResultSet resultSet) throws SQLException {
        String[] values = (String[]) resultSet.getArray("fields").getArray();
        EnumSet<CanvasShareField> fields = EnumSet.noneOf(CanvasShareField.class);
        for (String value : values) {
            fields.add(CanvasShareField.fromWire(value));
        }
        return fields;
    }

    private static SqlTypeValue textArray(Set<CanvasShareField> fields) {
        String[] values = fields.stream().sorted().map(CanvasShareField::wireValue).toArray(String[]::new);
        return (statement, index, sqlType, typeName) ->
                statement.setArray(index, statement.getConnection().createArrayOf("text", values));
    }
}

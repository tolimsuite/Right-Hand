package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasComment;
import cn.tolim.righthand.domain.canvas.CanvasCommentRepository;
import cn.tolim.righthand.domain.canvas.CanvasCommentStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcCanvasCommentRepository implements CanvasCommentRepository {

    private static final String COLUMNS =
            "comment_id, canvas_id, node_id, parent_id, author_id, body, status, created_at, updated_at";

    private final JdbcClient jdbc;

    public JdbcCanvasCommentRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void save(CanvasComment comment) {
        Validate.notNull(comment, "comment");
        jdbc.sql("""
                        insert into canvas_comments (comment_id, canvas_id, node_id, parent_id, author_id, body,
                                                     status, created_at, updated_at)
                        values (:commentId, :canvasId, :nodeId, :parentId, :authorId, :body, :status, :createdAt,
                                :updatedAt)
                        """)
                .param("commentId", UUID.fromString(comment.commentId().value()))
                .param("canvasId", UUID.fromString(comment.canvasId().value()))
                .param("nodeId", nullableUuid(comment.nodeId()))
                .param("parentId", nullableUuid(comment.parentId()))
                .param("authorId", comment.authorId())
                .param("body", comment.body())
                .param("status", comment.status().wireValue())
                .param("createdAt", comment.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", comment.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<CanvasComment> findById(Id canvasId, Id commentId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(commentId, "commentId");
        return jdbc.sql("select " + COLUMNS + " from canvas_comments"
                        + " where canvas_id = :canvasId and comment_id = :commentId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("commentId", UUID.fromString(commentId.value()))
                .query((resultSet, rowNumber) -> mapComment(resultSet))
                .optional();
    }

    @Override
    public List<CanvasComment> findByCanvas(Id canvasId, Id nodeId, CanvasCommentStatus status, int limit,
                                            int offset) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.range(offset, "offset", 0, Integer.MAX_VALUE);
        String sql = "select " + COLUMNS + " from canvas_comments where " + filter(nodeId, status)
                + " order by created_at desc, comment_id desc limit :limit offset :offset";
        return bindFilter(jdbc.sql(sql), canvasId, nodeId, status)
                .param("limit", limit)
                .param("offset", offset)
                .query((resultSet, rowNumber) -> mapComment(resultSet))
                .list();
    }

    @Override
    public long countByCanvas(Id canvasId, Id nodeId, CanvasCommentStatus status) {
        Validate.notNull(canvasId, "canvasId");
        String sql = "select count(*) from canvas_comments where " + filter(nodeId, status);
        return bindFilter(jdbc.sql(sql), canvasId, nodeId, status).query(Long.class).single();
    }

    @Override
    public boolean updateStatus(Id canvasId, Id commentId, CanvasCommentStatus status, Instant updatedAt) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(commentId, "commentId");
        Validate.notNull(status, "status");
        Validate.notNull(updatedAt, "updatedAt");
        return jdbc.sql("""
                        update canvas_comments set status = :status, updated_at = :updatedAt
                        where canvas_id = :canvasId and comment_id = :commentId
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("commentId", UUID.fromString(commentId.value()))
                .param("status", status.wireValue())
                .param("updatedAt", updatedAt.atOffset(ZoneOffset.UTC))
                .update() > 0;
    }

    @Override
    public boolean delete(Id canvasId, Id commentId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(commentId, "commentId");
        return jdbc.sql("delete from canvas_comments where canvas_id = :canvasId and comment_id = :commentId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("commentId", UUID.fromString(commentId.value()))
                .update() > 0;
    }

    private static String filter(Id nodeId, CanvasCommentStatus status) {
        StringBuilder filter = new StringBuilder("canvas_id = :canvasId");
        if (nodeId != null) {
            filter.append(" and node_id = :nodeId");
        }
        if (status != null) {
            filter.append(" and status = :status");
        }
        return filter.toString();
    }

    private static JdbcClient.StatementSpec bindFilter(JdbcClient.StatementSpec statement, Id canvasId, Id nodeId,
                                                       CanvasCommentStatus status) {
        JdbcClient.StatementSpec bound = statement.param("canvasId", UUID.fromString(canvasId.value()));
        if (nodeId != null) {
            bound = bound.param("nodeId", UUID.fromString(nodeId.value()));
        }
        if (status != null) {
            bound = bound.param("status", status.wireValue());
        }
        return bound;
    }

    static CanvasComment mapComment(ResultSet resultSet) throws SQLException {
        return new CanvasComment(
                Id.of(resultSet.getString("comment_id")),
                Id.of(resultSet.getString("canvas_id")),
                optionalId(resultSet.getString("node_id")),
                optionalId(resultSet.getString("parent_id")),
                resultSet.getString("author_id"),
                resultSet.getString("body"),
                CanvasCommentStatus.fromWire(resultSet.getString("status")),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    private static Id optionalId(String value) {
        return value == null ? null : Id.of(value);
    }

    private static UUID nullableUuid(Id id) {
        return id == null ? null : UUID.fromString(id.value());
    }
}

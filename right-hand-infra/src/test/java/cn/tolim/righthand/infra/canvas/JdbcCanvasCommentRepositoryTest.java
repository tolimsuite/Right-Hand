package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.CanvasComment;
import cn.tolim.righthand.domain.canvas.CanvasCommentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JdbcCanvasCommentRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-12-11T00:01:00Z");

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcCanvasCommentRepository repository = new JdbcCanvasCommentRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void saveWritesEveryColumnWithTheWireStatus() {
        when(spec.update()).thenReturn(1);
        CanvasComment comment = comment(null, null);

        repository.save(comment);

        verify(jdbc).sql(contains("insert into canvas_comments"));
        verify(spec).param("commentId", UUID.fromString(comment.commentId().value()));
        verify(spec).param("canvasId", UUID.fromString(comment.canvasId().value()));
        verify(spec).param(eq("nodeId"), isNull());
        verify(spec).param(eq("parentId"), isNull());
        verify(spec).param("authorId", "author");
        verify(spec).param("body", "hello");
        verify(spec).param("status", "open");
        verify(spec).param("createdAt", CREATED_AT.atOffset(ZoneOffset.UTC));
        verify(spec).param("updatedAt", CREATED_AT.atOffset(ZoneOffset.UTC));
    }

    @Test
    void saveBindsTheRepliesNodeAndParent() {
        when(spec.update()).thenReturn(1);
        Id nodeId = Id.generate();
        Id parentId = Id.generate();
        CanvasComment comment = comment(nodeId, parentId);

        repository.save(comment);

        verify(spec).param("nodeId", UUID.fromString(nodeId.value()));
        verify(spec).param("parentId", UUID.fromString(parentId.value()));
    }

    @Test
    void saveRejectsAMissingComment() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.save(null)).errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByCanvasFiltersByNodeAndStatus() {
        JdbcClient.MappedQuerySpec<CanvasComment> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        Id canvasId = Id.generate();
        Id nodeId = Id.generate();
        CanvasComment comment = comment(nodeId, null);
        when(query.list()).thenReturn(List.of(comment));

        assertEquals(List.of(comment), repository.findByCanvas(canvasId, nodeId, CanvasCommentStatus.OPEN, 10, 20));

        verify(jdbc).sql(contains("and node_id = :nodeId"));
        verify(jdbc).sql(contains("and status = :status"));
        verify(spec).param("nodeId", UUID.fromString(nodeId.value()));
        verify(spec).param("status", "open");
        verify(spec).param("limit", 10);
        verify(spec).param("offset", 20);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByCanvasOmitsAbsentFilters() {
        JdbcClient.MappedQuerySpec<CanvasComment> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of());

        repository.findByCanvas(Id.generate(), null, null, 10, 0);

        verify(spec, never()).param(eq("nodeId"), any());
        verify(spec, never()).param(eq("status"), any());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void countByCanvasReturnsTheFilteredTotal() {
        JdbcClient.MappedQuerySpec<Long> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(Long.class);
        when(query.single()).thenReturn(3L);

        assertEquals(3L, repository.countByCanvas(Id.generate(), null, CanvasCommentStatus.RESOLVED));
        verify(spec).param("status", "resolved");
    }

    @Test
    void findByIdReturnsTheStoredComment() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<CanvasComment> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        CanvasComment comment = comment(null, null);
        when(query.optional()).thenReturn(Optional.of(comment));

        assertEquals(Optional.of(comment), repository.findById(comment.canvasId(), comment.commentId()));
    }

    @Test
    void updateStatusReportsWhetherTheRowChanged() {
        when(spec.update()).thenReturn(0);

        assertEquals(false, repository.updateStatus(Id.generate(), Id.generate(), CanvasCommentStatus.RESOLVED,
                UPDATED_AT));
        verify(spec).param("status", "resolved");
        verify(spec).param("updatedAt", UPDATED_AT.atOffset(ZoneOffset.UTC));
    }

    @Test
    void deleteReportsWhetherTheRowExisted() {
        when(spec.update()).thenReturn(1);

        assertEquals(true, repository.delete(Id.generate(), Id.generate()));
        verify(jdbc).sql(contains("delete from canvas_comments"));
    }

    @Test
    void mapCommentReadsTheRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        CanvasComment expected = comment(null, null);
        when(resultSet.getString("comment_id")).thenReturn(expected.commentId().value());
        when(resultSet.getString("canvas_id")).thenReturn(expected.canvasId().value());
        when(resultSet.getString("node_id")).thenReturn(null);
        when(resultSet.getString("parent_id")).thenReturn(null);
        when(resultSet.getString("author_id")).thenReturn("author");
        when(resultSet.getString("body")).thenReturn("hello");
        when(resultSet.getString("status")).thenReturn("open");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));
        when(resultSet.getObject("updated_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        CanvasComment mapped = JdbcCanvasCommentRepository.mapComment(resultSet);

        assertEquals(expected, mapped);
        assertNull(mapped.nodeId());
    }

    private static CanvasComment comment(Id nodeId, Id parentId) {
        return new CanvasComment(Id.generate(), Id.generate(), nodeId, parentId, "author", "hello",
                CanvasCommentStatus.OPEN, CREATED_AT, CREATED_AT);
    }
}

package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.NodeMediaVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcNodeMediaVersionRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcNodeMediaVersionRepository repository = new JdbcNodeMediaVersionRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void saveWritesEveryColumn() {
        when(spec.update()).thenReturn(1);
        NodeMediaVersion version = version(4, "author");

        repository.save(version);

        verify(jdbc).sql(contains("insert into canvas_node_media_versions"));
        verify(spec).param("mediaVersionId", UUID.fromString(version.mediaVersionId().value()));
        verify(spec).param("canvasId", UUID.fromString(version.canvasId().value()));
        verify(spec).param("nodeId", UUID.fromString(version.nodeId().value()));
        verify(spec).param("assetId", UUID.fromString(version.assetId().value()));
        verify(spec).param("mediaType", "image/png");
        verify(spec).param("version", 4);
        verify(spec).param("createdBy", "author");
        verify(spec).param("createdAt", CREATED_AT.atOffset(ZoneOffset.UTC));
    }

    @Test
    void maxVersionReadsTheNodeMaximum() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<Integer> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(Integer.class);
        when(query.single()).thenReturn(7);

        assertEquals(7, repository.maxVersion(Id.generate(), Id.generate()));
        verify(jdbc).sql(contains("coalesce(max(version), 0)"));
    }

    @Test
    void findByNodePagesNewestFirst() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<NodeMediaVersion> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        NodeMediaVersion version = version(2, null);
        when(query.list()).thenReturn(List.of(version));

        assertEquals(List.of(version), repository.findByNode(Id.generate(), Id.generate(), 5, 10));
        verify(jdbc).sql(contains("order by version desc"));
        verify(spec).param("limit", 5);
        verify(spec).param("offset", 10);
    }

    @Test
    void countByNodeReturnsTheNodeTotal() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<Long> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(Long.class);
        when(query.single()).thenReturn(2L);

        assertEquals(2L, repository.countByNode(Id.generate(), Id.generate()));
    }

    @Test
    void pruneBelowDeletesOlderVersions() {
        when(spec.update()).thenReturn(3);

        assertEquals(3, repository.pruneBelow(Id.generate(), Id.generate(), 5));
        verify(jdbc).sql(contains("version < :oldestKeptVersion"));
        verify(spec).param("oldestKeptVersion", 5);
    }

    @Test
    void mapVersionReadsTheRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        NodeMediaVersion expected = version(3, "author");
        when(resultSet.getString("media_version_id")).thenReturn(expected.mediaVersionId().value());
        when(resultSet.getString("canvas_id")).thenReturn(expected.canvasId().value());
        when(resultSet.getString("node_id")).thenReturn(expected.nodeId().value());
        when(resultSet.getString("asset_id")).thenReturn(expected.assetId().value());
        when(resultSet.getString("media_type")).thenReturn("image/png");
        when(resultSet.getInt("version")).thenReturn(3);
        when(resultSet.getString("created_by")).thenReturn("author");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        assertEquals(expected, JdbcNodeMediaVersionRepository.mapVersion(resultSet));
    }

    private static NodeMediaVersion version(int number, String createdBy) {
        return new NodeMediaVersion(Id.generate(), Id.generate(), Id.generate(), Id.generate(), "image/png",
                number, createdBy, CREATED_AT);
    }
}

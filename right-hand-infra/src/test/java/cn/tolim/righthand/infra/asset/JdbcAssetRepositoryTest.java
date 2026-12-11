package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.MediaAsset;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JdbcAssetRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final String SHA256 = "a".repeat(64);

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcAssetRepository repository = new JdbcAssetRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByIdReturnsMappedAsset() {
        Id assetId = Id.generate();
        MediaAsset asset = asset(assetId, null);
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.optional()).thenReturn(Optional.of(asset));

        assertEquals(Optional.of(asset), repository.findById(assetId));
        verify(spec).param("assetId", UUID.fromString(assetId.value()));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByTaskReturnsNewestFirst() {
        Id taskId = Id.generate();
        MediaAsset asset = asset(Id.generate(), taskId);
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of(asset));

        assertEquals(List.of(asset), repository.findByTask(taskId));
        verify(jdbc).sql(contains("order by created_at desc"));
        verify(spec).param("taskId", UUID.fromString(taskId.value()));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByCanvasReturnsNewestFirst() {
        Id canvasId = Id.generate();
        MediaAsset asset = asset(Id.generate(), null);
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of(asset));

        assertEquals(List.of(asset), repository.findByCanvas(canvasId));
        verify(jdbc).sql(contains("where canvas_id = :canvasId"));
        verify(jdbc).sql(contains("order by created_at desc"));
        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
    }

    @Test
    void saveWritesEveryColumn() {
        when(spec.update()).thenReturn(1);
        Id assetId = Id.generate();
        Id taskId = Id.generate();
        Id canvasId = Id.generate();
        MediaAsset asset = new MediaAsset(assetId, taskId, canvasId, "file:///assets/v.mp4", "video/mp4",
                2048L, 640, 480, 1500L, SHA256, CREATED_AT);

        repository.save(asset);

        verify(spec).update();
        verify(spec).param("assetId", UUID.fromString(assetId.value()));
        verify(spec).param("taskId", UUID.fromString(taskId.value()));
        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        verify(spec).param("uri", "file:///assets/v.mp4");
        verify(spec).param("mimeType", "video/mp4");
        verify(spec).param("sizeBytes", 2048L);
        verify(spec).param("width", 640);
        verify(spec).param("height", 480);
        verify(spec).param("durationMillis", 1500L);
        verify(spec).param("sha256", SHA256);
        verify(spec).param("createdAt", CREATED_AT.atOffset(ZoneOffset.UTC));
    }

    @Test
    void saveBindsNullForAbsentOptionalColumns() {
        when(spec.update()).thenReturn(1);
        repository.save(asset(Id.generate(), null));

        verify(spec).param(eq("taskId"), isNull());
        verify(spec).param(eq("canvasId"), isNull());
        verify(spec).param(eq("width"), isNull());
        verify(spec).param(eq("height"), isNull());
        verify(spec).param(eq("durationMillis"), isNull());
        verify(spec).param(eq("sha256"), isNull());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findDeletedBeforeSelectsSoftDeletedRowsOlderThanTheCutoff() {
        MediaAsset asset = asset(Id.generate(), null);
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of(asset));

        assertEquals(List.of(asset), repository.findDeletedBefore(CREATED_AT, 25));

        verify(jdbc).sql(contains("deleted_at is not null and deleted_at < :cutoff"));
        verify(jdbc).sql(contains("order by deleted_at"));
        verify(spec).param("cutoff", CREATED_AT.atOffset(ZoneOffset.UTC));
        verify(spec).param("limit", 25);
    }

    @Test
    void findDeletedBeforeRejectsAnOutOfRangeBatchSizeOrMissingCutoff() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findDeletedBefore(CREATED_AT, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findDeletedBefore(CREATED_AT, 1001)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findDeletedBefore(null, 10)).errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void softDeleteMarksTheAssetWithTheGivenInstant() {
        when(spec.update()).thenReturn(1);
        Id assetId = Id.generate();

        repository.softDelete(assetId, CREATED_AT);

        verify(jdbc).sql(contains("set deleted_at = :deletedAt"));
        verify(spec).param("assetId", UUID.fromString(assetId.value()));
        verify(spec).param("deletedAt", CREATED_AT.atOffset(ZoneOffset.UTC));
        verify(spec).update();
    }

    @Test
    void purgeDeletesTheAssetRow() {
        when(spec.update()).thenReturn(1);
        Id assetId = Id.generate();

        repository.purge(assetId);

        verify(jdbc).sql(contains("delete from media_assets"));
        verify(spec).param("assetId", UUID.fromString(assetId.value()));
        verify(spec).update();
    }

    @Test
    void mapAssetReadsEveryPresentColumn() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id assetId = Id.generate();
        Id taskId = Id.generate();
        Id canvasId = Id.generate();
        when(resultSet.getString("asset_id")).thenReturn(assetId.value());
        when(resultSet.getString("task_id")).thenReturn(taskId.value());
        when(resultSet.getString("canvas_id")).thenReturn(canvasId.value());
        when(resultSet.getString("uri")).thenReturn("file:///assets/v.mp4");
        when(resultSet.getString("mime_type")).thenReturn("video/mp4");
        when(resultSet.getLong("size_bytes")).thenReturn(2048L);
        when(resultSet.getInt("width")).thenReturn(640);
        when(resultSet.getInt("height")).thenReturn(480);
        when(resultSet.getLong("duration_ms")).thenReturn(1500L);
        when(resultSet.getString("sha256")).thenReturn(SHA256);
        when(resultSet.wasNull()).thenReturn(false);
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        MediaAsset asset = JdbcAssetRepository.mapAsset(resultSet);

        assertEquals(assetId, asset.assetId());
        assertEquals(taskId, asset.taskId());
        assertEquals(canvasId, asset.canvasId());
        assertEquals("file:///assets/v.mp4", asset.uri());
        assertEquals("video/mp4", asset.mediaType());
        assertEquals(2048L, asset.sizeBytes());
        assertEquals(640, asset.width());
        assertEquals(480, asset.height());
        assertEquals(1500L, asset.durationMillis());
        assertEquals(SHA256, asset.sha256());
        assertEquals(CREATED_AT, asset.createdAt());
    }

    @Test
    void mapAssetReadsNullsForAbsentOptionalColumns() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id assetId = Id.generate();
        when(resultSet.getString("asset_id")).thenReturn(assetId.value());
        when(resultSet.getString("uri")).thenReturn("file:///assets/a.png");
        when(resultSet.getString("mime_type")).thenReturn("image/png");
        when(resultSet.getLong("size_bytes")).thenReturn(10L);
        when(resultSet.wasNull()).thenReturn(true);
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        MediaAsset asset = JdbcAssetRepository.mapAsset(resultSet);

        assertEquals(assetId, asset.assetId());
        assertNull(asset.taskId());
        assertNull(asset.canvasId());
        assertNull(asset.width());
        assertNull(asset.height());
        assertNull(asset.durationMillis());
        assertNull(asset.sha256());
        assertEquals(CREATED_AT, asset.createdAt());
    }

    private static MediaAsset asset(Id assetId, Id taskId) {
        return new MediaAsset(assetId, taskId, null, "file:///assets/a.png", "image/png",
                10L, null, null, null, null, CREATED_AT);
    }
}

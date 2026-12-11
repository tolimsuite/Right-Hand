package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.CanvasShare;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

class JdbcShareRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final Instant EXPIRES_AT = Instant.parse("2026-12-18T00:00:00Z");
    private static final String TOKEN = "a".repeat(43);

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcShareRepository repository = new JdbcShareRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void saveWritesEveryColumnIncludingTheExpiry() {
        when(spec.update()).thenReturn(1);
        CanvasShare share = share(EXPIRES_AT);

        repository.save(share);

        verify(jdbc).sql(contains("insert into canvas_shares"));
        verify(spec).param("shareId", UUID.fromString(share.shareId().value()));
        verify(spec).param("canvasId", UUID.fromString(share.canvasId().value()));
        verify(spec).param("token", TOKEN);
        verify(spec).param("createdAt", CREATED_AT.atOffset(ZoneOffset.UTC));
        verify(spec).param("expiresAt", EXPIRES_AT.atOffset(ZoneOffset.UTC));
        verify(spec).update();
    }

    @Test
    void saveBindsNullWhenTheShareNeverExpires() {
        when(spec.update()).thenReturn(1);

        repository.save(share(null));

        verify(spec).param(eq("expiresAt"), isNull());
    }

    @Test
    void saveRejectsAMissingShare() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.save(null)).errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByTokenBindsTheTokenAsText() {
        CanvasShare share = share(EXPIRES_AT);
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.optional()).thenReturn(Optional.of(share));

        assertEquals(Optional.of(share), repository.findByToken(TOKEN));
        verify(jdbc).sql(contains("from canvas_shares where token = :token"));
        verify(spec).param("token", TOKEN);
    }

    @Test
    void findByTokenRejectsABlankToken() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findByToken(" ")).errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByCanvasBindsTheUuidAndOrdersNewestFirst() {
        Id canvasId = Id.generate();
        CanvasShare share = share(EXPIRES_AT);
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of(share));

        assertEquals(List.of(share), repository.findByCanvas(canvasId));

        verify(jdbc).sql(contains("where canvas_id = :canvasId"));
        verify(jdbc).sql(contains("order by created_at desc"));
        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
    }

    @Test
    void findByCanvasRejectsAMissingCanvasId() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findByCanvas(null)).errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void revokeReportsWhetherTheRowWasDeleted() {
        Id shareId = Id.generate();
        when(spec.update()).thenReturn(1);

        assertTrue(repository.revoke(shareId));
        verify(jdbc).sql(contains("delete from canvas_shares where share_id = :shareId"));
        verify(spec).param("shareId", UUID.fromString(shareId.value()));

        when(spec.update()).thenReturn(0);
        assertFalse(repository.revoke(shareId));
    }

    @Test
    void revokeRejectsAMissingShareId() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.revoke(null)).errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void mapShareReadsEveryPresentColumn() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id shareId = Id.generate();
        Id canvasId = Id.generate();
        when(resultSet.getString("share_id")).thenReturn(shareId.value());
        when(resultSet.getString("canvas_id")).thenReturn(canvasId.value());
        when(resultSet.getString("token")).thenReturn(TOKEN);
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));
        when(resultSet.getObject("expires_at", OffsetDateTime.class))
                .thenReturn(EXPIRES_AT.atOffset(ZoneOffset.UTC));

        CanvasShare share = JdbcShareRepository.mapShare(resultSet);

        assertEquals(shareId, share.shareId());
        assertEquals(canvasId, share.canvasId());
        assertEquals(TOKEN, share.token());
        assertEquals(CREATED_AT, share.createdAt());
        assertEquals(EXPIRES_AT, share.expiresAt());
    }

    @Test
    void mapShareReadsANullExpiry() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id shareId = Id.generate();
        when(resultSet.getString("share_id")).thenReturn(shareId.value());
        when(resultSet.getString("canvas_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("token")).thenReturn(TOKEN);
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));
        when(resultSet.getObject("expires_at", OffsetDateTime.class)).thenReturn(null);

        CanvasShare share = JdbcShareRepository.mapShare(resultSet);

        assertNull(share.expiresAt());
    }

    private static CanvasShare share(Instant expiresAt) {
        return new CanvasShare(Id.generate(), Id.generate(), TOKEN, CREATED_AT, expiresAt);
    }
}

package cn.tolim.righthand.infra.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileStatus;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JdbcVoiceProfileRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcVoiceProfileRepository repository = new JdbcVoiceProfileRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void saveWritesEveryColumn() {
        when(spec.update()).thenReturn(1);
        VoiceProfile profile = profile(Id.generate(), Id.generate());

        repository.save(profile);

        verify(spec).update();
        verify(spec).param("voiceProfileId", UUID.fromString(profile.voiceProfileId().value()));
        verify(spec).param("name", "Narrator");
        verify(spec).param("provider", "openai");
        verify(spec).param("model", "tts-1");
        verify(spec).param("voiceId", "alloy");
        verify(spec).param("sampleAssetId", UUID.fromString(profile.sampleAssetId().value()));
        verify(spec).param("status", "READY");
        verify(spec).param("createdAt", CREATED_AT.atOffset(ZoneOffset.UTC));
    }

    @Test
    void saveBindsNullForAnAbsentSampleAsset() {
        when(spec.update()).thenReturn(1);

        repository.save(profile(Id.generate(), null));

        verify(spec).param(eq("sampleAssetId"), isNull());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByIdReturnsTheMappedProfile() {
        VoiceProfile profile = profile(Id.generate(), Id.generate());
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.optional()).thenReturn(Optional.of(profile));

        assertEquals(Optional.of(profile), repository.findById(profile.voiceProfileId()));
        verify(spec).param("voiceProfileId", UUID.fromString(profile.voiceProfileId().value()));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findAllBindsPaginationAndOrdersNewestFirst() {
        VoiceProfile profile = profile(Id.generate(), null);
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of(profile));

        assertEquals(List.of(profile), repository.findAll(20, 40));

        verify(jdbc).sql(contains("order by created_at desc, voice_profile_id desc limit :limit offset :offset"));
        verify(spec).param("limit", 20);
        verify(spec).param("offset", 40);
    }

    @Test
    void findAllRejectsOutOfRangePagination() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findAll(0, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findAll(10, -1)).errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void countReturnsTheStoredRowCount() {
        JdbcClient.MappedQuerySpec count = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(count).when(spec).query(Long.class);
        when(count.single()).thenReturn(3L);

        assertEquals(3, repository.count());
        verify(jdbc).sql(contains("select count(*) from voice_profiles"));
    }

    @Test
    void deleteReportsWhetherARowWasRemoved() {
        when(spec.update()).thenReturn(1, 0);
        Id voiceProfileId = Id.generate();

        assertTrue(repository.delete(voiceProfileId));
        assertFalse(repository.delete(voiceProfileId));

        verify(jdbc, times(2))
                .sql(contains("delete from voice_profiles where voice_profile_id = :voiceProfileId"));
        verify(spec, times(2)).param("voiceProfileId", UUID.fromString(voiceProfileId.value()));
    }

    @Test
    void mapProfileReadsEveryColumn() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id voiceProfileId = Id.generate();
        Id sampleAssetId = Id.generate();
        when(resultSet.getString("voice_profile_id")).thenReturn(voiceProfileId.value());
        when(resultSet.getString("name")).thenReturn("Narrator");
        when(resultSet.getString("provider")).thenReturn("openai");
        when(resultSet.getString("model")).thenReturn("tts-1");
        when(resultSet.getString("voice_id")).thenReturn("alloy");
        when(resultSet.getString("sample_asset_id")).thenReturn(sampleAssetId.value());
        when(resultSet.getString("status")).thenReturn("DISABLED");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        VoiceProfile profile = JdbcVoiceProfileRepository.mapProfile(resultSet);

        assertEquals(voiceProfileId, profile.voiceProfileId());
        assertEquals("Narrator", profile.name());
        assertEquals("openai", profile.provider());
        assertEquals("tts-1", profile.model());
        assertEquals("alloy", profile.voiceId());
        assertEquals(sampleAssetId, profile.sampleAssetId());
        assertEquals(VoiceProfileStatus.DISABLED, profile.status());
        assertEquals(CREATED_AT, profile.createdAt());
    }

    @Test
    void mapProfileReadsNullForAnAbsentSampleAsset() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("voice_profile_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("name")).thenReturn("Narrator");
        when(resultSet.getString("provider")).thenReturn("openai");
        when(resultSet.getString("model")).thenReturn("tts-1");
        when(resultSet.getString("status")).thenReturn("PENDING");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        VoiceProfile profile = JdbcVoiceProfileRepository.mapProfile(resultSet);

        assertNull(profile.sampleAssetId());
    }

    private static VoiceProfile profile(Id voiceProfileId, Id sampleAssetId) {
        return new VoiceProfile(voiceProfileId, "Narrator", "openai", "tts-1", "alloy", sampleAssetId,
                VoiceProfileStatus.READY, CREATED_AT);
    }
}

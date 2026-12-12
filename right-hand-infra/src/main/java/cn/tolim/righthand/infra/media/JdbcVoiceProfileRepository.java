package cn.tolim.righthand.infra.media;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileRepository;
import cn.tolim.righthand.domain.media.VoiceProfileStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcVoiceProfileRepository implements VoiceProfileRepository {

    private static final String COLUMNS =
            "voice_profile_id, name, provider, model, voice_id, sample_asset_id, status, created_at";

    private final JdbcClient jdbc;

    public JdbcVoiceProfileRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void save(VoiceProfile profile) {
        Validate.notNull(profile, "profile");
        Id sampleAssetId = profile.sampleAssetId();
        jdbc.sql("""
                        insert into voice_profiles (voice_profile_id, name, provider, model, voice_id,
                                                   sample_asset_id, status, created_at)
                        values (:voiceProfileId, :name, :provider, :model, :voiceId, :sampleAssetId,
                                :status, :createdAt)
                        """)
                .param("voiceProfileId", UUID.fromString(profile.voiceProfileId().value()))
                .param("name", profile.name())
                .param("provider", profile.provider())
                .param("model", profile.model())
                .param("voiceId", profile.voiceId())
                .param("sampleAssetId", sampleAssetId == null ? null : UUID.fromString(sampleAssetId.value()))
                .param("status", profile.status().wireValue())
                .param("createdAt", profile.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<VoiceProfile> findById(Id voiceProfileId) {
        Validate.notNull(voiceProfileId, "voiceProfileId");
        return jdbc.sql("select " + COLUMNS + " from voice_profiles where voice_profile_id = :voiceProfileId")
                .param("voiceProfileId", UUID.fromString(voiceProfileId.value()))
                .query((resultSet, rowNumber) -> mapProfile(resultSet))
                .optional();
    }

    @Override
    public List<VoiceProfile> findAll(int limit, int offset) {
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.range(offset, "offset", 0, Integer.MAX_VALUE);
        return jdbc.sql("select " + COLUMNS + " from voice_profiles"
                        + " order by created_at desc, voice_profile_id desc limit :limit offset :offset")
                .param("limit", limit)
                .param("offset", offset)
                .query((resultSet, rowNumber) -> mapProfile(resultSet))
                .list();
    }

    @Override
    public long count() {
        return jdbc.sql("select count(*) from voice_profiles").query(Long.class).single();
    }

    @Override
    public boolean delete(Id voiceProfileId) {
        Validate.notNull(voiceProfileId, "voiceProfileId");
        return jdbc.sql("delete from voice_profiles where voice_profile_id = :voiceProfileId")
                .param("voiceProfileId", UUID.fromString(voiceProfileId.value()))
                .update() > 0;
    }

    static VoiceProfile mapProfile(ResultSet resultSet) throws SQLException {
        return new VoiceProfile(
                Id.of(resultSet.getString("voice_profile_id")),
                resultSet.getString("name"),
                resultSet.getString("provider"),
                resultSet.getString("model"),
                resultSet.getString("voice_id"),
                idOrNull(resultSet.getString("sample_asset_id")),
                VoiceProfileStatus.fromWire(resultSet.getString("status")),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static Id idOrNull(String value) {
        return value == null ? null : Id.of(value);
    }
}

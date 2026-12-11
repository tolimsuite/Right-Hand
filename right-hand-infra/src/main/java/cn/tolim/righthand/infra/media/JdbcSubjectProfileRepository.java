package cn.tolim.righthand.infra.media;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.media.SubjectProfile;
import cn.tolim.righthand.domain.media.SubjectProfileRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcSubjectProfileRepository implements SubjectProfileRepository {

    private final JdbcClient jdbc;

    public JdbcSubjectProfileRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void save(SubjectProfile profile) {
        Validate.notNull(profile, "profile");
        jdbc.sql("""
                        insert into subject_profiles (subject_profile_id, name, description, created_at)
                        values (:subjectProfileId, :name, :description, :createdAt)
                        """)
                .param("subjectProfileId", UUID.fromString(profile.subjectProfileId().value()))
                .param("name", profile.name())
                .param("description", profile.description())
                .param("createdAt", profile.createdAt().atOffset(ZoneOffset.UTC))
                .update();
        for (int position = 0; position < profile.assetIds().size(); position++) {
            jdbc.sql("""
                            insert into subject_profile_assets (subject_profile_id, asset_id, position)
                            values (:subjectProfileId, :assetId, :position)
                            """)
                    .param("subjectProfileId", UUID.fromString(profile.subjectProfileId().value()))
                    .param("assetId", UUID.fromString(profile.assetIds().get(position).value()))
                    .param("position", position)
                    .update();
        }
    }

    @Override
    public Optional<SubjectProfile> findById(Id subjectProfileId) {
        Validate.notNull(subjectProfileId, "subjectProfileId");
        return jdbc.sql("""
                        select subject_profile_id, name, description, created_at
                        from subject_profiles where subject_profile_id = :subjectProfileId
                        """)
                .param("subjectProfileId", UUID.fromString(subjectProfileId.value()))
                .query((resultSet, rowNumber) -> mapProfile(resultSet, findAssetIds(subjectProfileId)))
                .optional();
    }

    @Override
    public List<SubjectProfile> findAll(int limit, int offset) {
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.range(offset, "offset", 0, Integer.MAX_VALUE);
        return jdbc.sql("""
                        select subject_profile_id, name, description, created_at
                        from subject_profiles
                        order by created_at desc, subject_profile_id desc limit :limit offset :offset
                        """)
                .param("limit", limit)
                .param("offset", offset)
                .query((resultSet, rowNumber) -> mapProfile(resultSet,
                        findAssetIds(Id.of(resultSet.getString("subject_profile_id")))))
                .list();
    }

    @Override
    public long count() {
        return jdbc.sql("select count(*) from subject_profiles").query(Long.class).single();
    }

    @Override
    public boolean delete(Id subjectProfileId) {
        Validate.notNull(subjectProfileId, "subjectProfileId");
        return jdbc.sql("delete from subject_profiles where subject_profile_id = :subjectProfileId")
                .param("subjectProfileId", UUID.fromString(subjectProfileId.value()))
                .update() > 0;
    }

    private List<Id> findAssetIds(Id subjectProfileId) {
        return jdbc.sql("""
                        select asset_id from subject_profile_assets
                        where subject_profile_id = :subjectProfileId
                        order by position
                        """)
                .param("subjectProfileId", UUID.fromString(subjectProfileId.value()))
                .query(String.class)
                .list()
                .stream()
                .map(Id::of)
                .toList();
    }

    static SubjectProfile mapProfile(ResultSet resultSet, List<Id> assetIds) throws SQLException {
        return new SubjectProfile(
                Id.of(resultSet.getString("subject_profile_id")),
                resultSet.getString("name"),
                resultSet.getString("description"),
                assetIds,
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}

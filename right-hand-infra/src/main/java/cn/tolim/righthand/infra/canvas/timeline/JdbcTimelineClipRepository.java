package cn.tolim.righthand.infra.canvas.timeline;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.timeline.TimelineClip;
import cn.tolim.righthand.domain.timeline.TimelineClipRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcTimelineClipRepository implements TimelineClipRepository {

    private static final String COLUMNS =
            "clip_id, track_id, asset_id, start_ms, end_ms, offset_ms, subtitle_text, created_at, updated_at";

    private final JdbcClient jdbc;

    public JdbcTimelineClipRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void save(TimelineClip clip) {
        Validate.notNull(clip, "clip");
        jdbc.sql("""
                        insert into timeline_clips (clip_id, track_id, asset_id, start_ms, end_ms, offset_ms,
                                                    subtitle_text, created_at, updated_at)
                        values (:clipId, :trackId, :assetId, :startMs, :endMs, :offsetMs, :subtitleText,
                                :createdAt, :updatedAt)
                        """)
                .param("clipId", UUID.fromString(clip.clipId().value()))
                .param("trackId", UUID.fromString(clip.trackId().value()))
                .param("assetId", nullableUuid(clip.assetId()))
                .param("startMs", clip.startMs())
                .param("endMs", clip.endMs())
                .param("offsetMs", clip.offsetMs())
                .param("subtitleText", clip.subtitleText())
                .param("createdAt", clip.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", clip.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void update(TimelineClip clip) {
        Validate.notNull(clip, "clip");
        jdbc.sql("""
                        update timeline_clips set asset_id = :assetId, start_ms = :startMs, end_ms = :endMs,
                                                  offset_ms = :offsetMs, subtitle_text = :subtitleText,
                                                  updated_at = :updatedAt
                        where track_id = :trackId and clip_id = :clipId
                        """)
                .param("trackId", UUID.fromString(clip.trackId().value()))
                .param("clipId", UUID.fromString(clip.clipId().value()))
                .param("assetId", nullableUuid(clip.assetId()))
                .param("startMs", clip.startMs())
                .param("endMs", clip.endMs())
                .param("offsetMs", clip.offsetMs())
                .param("subtitleText", clip.subtitleText())
                .param("updatedAt", clip.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<TimelineClip> findById(Id trackId, Id clipId) {
        Validate.notNull(trackId, "trackId");
        Validate.notNull(clipId, "clipId");
        return jdbc.sql("select " + COLUMNS + " from timeline_clips"
                        + " where track_id = :trackId and clip_id = :clipId")
                .param("trackId", UUID.fromString(trackId.value()))
                .param("clipId", UUID.fromString(clipId.value()))
                .query((resultSet, rowNumber) -> mapClip(resultSet))
                .optional();
    }

    @Override
    public List<TimelineClip> findByTrack(Id trackId) {
        Validate.notNull(trackId, "trackId");
        return jdbc.sql("select " + COLUMNS + " from timeline_clips where track_id = :trackId"
                        + " order by start_ms asc, clip_id asc")
                .param("trackId", UUID.fromString(trackId.value()))
                .query((resultSet, rowNumber) -> mapClip(resultSet))
                .list();
    }

    @Override
    public List<TimelineClip> findByTrackIds(List<Id> trackIds) {
        Validate.notNull(trackIds, "trackIds");
        if (trackIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("select " + COLUMNS + " from timeline_clips where track_id in (:trackIds)"
                        + " order by start_ms asc, clip_id asc")
                .param("trackIds", trackIds.stream().map(trackId -> UUID.fromString(trackId.value())).toList())
                .query((resultSet, rowNumber) -> mapClip(resultSet))
                .list();
    }

    @Override
    public List<TimelineClip> findOverlapping(Id trackId, long startMs, long endMs, Id excludedClipId) {
        Validate.notNull(trackId, "trackId");
        String sql = "select " + COLUMNS + " from timeline_clips"
                + " where track_id = :trackId and start_ms < :endMs and end_ms > :startMs"
                + (excludedClipId == null ? "" : " and clip_id <> :excludedClipId");
        JdbcClient.StatementSpec statement = jdbc.sql(sql)
                .param("trackId", UUID.fromString(trackId.value()))
                .param("startMs", startMs)
                .param("endMs", endMs);
        if (excludedClipId != null) {
            statement = statement.param("excludedClipId", UUID.fromString(excludedClipId.value()));
        }
        return statement.query((resultSet, rowNumber) -> mapClip(resultSet)).list();
    }

    @Override
    public boolean delete(Id trackId, Id clipId) {
        Validate.notNull(trackId, "trackId");
        Validate.notNull(clipId, "clipId");
        return jdbc.sql("delete from timeline_clips where track_id = :trackId and clip_id = :clipId")
                .param("trackId", UUID.fromString(trackId.value()))
                .param("clipId", UUID.fromString(clipId.value()))
                .update() > 0;
    }

    static TimelineClip mapClip(ResultSet resultSet) throws SQLException {
        return new TimelineClip(
                Id.of(resultSet.getString("clip_id")),
                Id.of(resultSet.getString("track_id")),
                nullableId(resultSet, "asset_id"),
                resultSet.getLong("start_ms"),
                resultSet.getLong("end_ms"),
                resultSet.getLong("offset_ms"),
                resultSet.getString("subtitle_text"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    static UUID nullableUuid(Id id) {
        return id == null ? null : UUID.fromString(id.value());
    }

    static Id nullableId(ResultSet resultSet, String column) throws SQLException {
        UUID value = resultSet.getObject(column, UUID.class);
        return value == null ? null : Id.of(value.toString());
    }
}

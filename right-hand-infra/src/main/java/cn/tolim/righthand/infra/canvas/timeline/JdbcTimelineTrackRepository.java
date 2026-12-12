package cn.tolim.righthand.infra.canvas.timeline;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.timeline.TimelineTrack;
import cn.tolim.righthand.domain.timeline.TimelineTrackRepository;
import cn.tolim.righthand.domain.timeline.TimelineTrackType;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcTimelineTrackRepository implements TimelineTrackRepository {

    private static final String COLUMNS = "track_id, canvas_id, track_type, ordinal, created_at, updated_at";

    private final JdbcClient jdbc;

    public JdbcTimelineTrackRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void save(TimelineTrack track) {
        Validate.notNull(track, "track");
        jdbc.sql("""
                        insert into timeline_tracks (track_id, canvas_id, track_type, ordinal, created_at, updated_at)
                        values (:trackId, :canvasId, :trackType, :ordinal, :createdAt, :updatedAt)
                        """)
                .param("trackId", UUID.fromString(track.trackId().value()))
                .param("canvasId", UUID.fromString(track.canvasId().value()))
                .param("trackType", track.trackType().wireValue())
                .param("ordinal", track.ordinal())
                .param("createdAt", track.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", track.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public void update(TimelineTrack track) {
        Validate.notNull(track, "track");
        jdbc.sql("""
                        update timeline_tracks set track_type = :trackType, ordinal = :ordinal,
                                                   updated_at = :updatedAt
                        where canvas_id = :canvasId and track_id = :trackId
                        """)
                .param("canvasId", UUID.fromString(track.canvasId().value()))
                .param("trackId", UUID.fromString(track.trackId().value()))
                .param("trackType", track.trackType().wireValue())
                .param("ordinal", track.ordinal())
                .param("updatedAt", track.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<TimelineTrack> findById(Id canvasId, Id trackId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(trackId, "trackId");
        return jdbc.sql("select " + COLUMNS + " from timeline_tracks"
                        + " where canvas_id = :canvasId and track_id = :trackId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("trackId", UUID.fromString(trackId.value()))
                .query((resultSet, rowNumber) -> mapTrack(resultSet))
                .optional();
    }

    @Override
    public List<TimelineTrack> findByCanvas(Id canvasId, int limit, int offset) {
        Validate.notNull(canvasId, "canvasId");
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.range(offset, "offset", 0, Integer.MAX_VALUE);
        return jdbc.sql("select " + COLUMNS + " from timeline_tracks where canvas_id = :canvasId"
                        + " order by ordinal asc, track_id asc limit :limit offset :offset")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("limit", limit)
                .param("offset", offset)
                .query((resultSet, rowNumber) -> mapTrack(resultSet))
                .list();
    }

    @Override
    public long countByCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("select count(*) from timeline_tracks where canvas_id = :canvasId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query(Long.class)
                .single();
    }

    @Override
    public int maxOrdinal(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return jdbc.sql("select coalesce(max(ordinal), -1) from timeline_tracks where canvas_id = :canvasId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query(Integer.class)
                .single();
    }

    @Override
    public boolean delete(Id canvasId, Id trackId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(trackId, "trackId");
        return jdbc.sql("delete from timeline_tracks where canvas_id = :canvasId and track_id = :trackId")
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("trackId", UUID.fromString(trackId.value()))
                .update() > 0;
    }

    static TimelineTrack mapTrack(ResultSet resultSet) throws SQLException {
        return new TimelineTrack(
                Id.of(resultSet.getString("track_id")),
                Id.of(resultSet.getString("canvas_id")),
                TimelineTrackType.fromWire(resultSet.getString("track_type")),
                resultSet.getInt("ordinal"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}

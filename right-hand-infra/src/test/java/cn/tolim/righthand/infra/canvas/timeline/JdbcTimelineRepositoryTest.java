package cn.tolim.righthand.infra.canvas.timeline;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.timeline.TimelineClip;
import cn.tolim.righthand.domain.timeline.TimelineTrack;
import cn.tolim.righthand.domain.timeline.TimelineTrackType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class JdbcTimelineRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;
    private static JdbcTimelineTrackRepository tracks;
    private static JdbcTimelineClipRepository clips;
    private static Id canvasId;

    @BeforeAll
    static void migrateAndOpenClient() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        tracks = new JdbcTimelineTrackRepository(jdbc);
        clips = new JdbcTimelineClipRepository(jdbc);
    }

    @BeforeEach
    void reseedCanvas() {
        jdbc.sql("delete from timeline_tracks").update();
        jdbc.sql("delete from canvases").update();
        canvasId = seedCanvas();
    }

    @Test
    void tracksRoundTripScopedToTheirCanvas() {
        Id otherCanvasId = seedCanvas();
        TimelineTrack video = track(TimelineTrackType.VIDEO, 0);
        TimelineTrack audio = track(TimelineTrackType.AUDIO, 1);
        tracks.save(video);
        tracks.save(audio);

        assertEquals(Optional.of(video), tracks.findById(canvasId, video.trackId()));
        assertTrue(tracks.findById(otherCanvasId, video.trackId()).isEmpty());
        assertEquals(2, tracks.countByCanvas(canvasId));
        assertEquals(1, tracks.maxOrdinal(canvasId));
        assertEquals(List.of(video.trackId(), audio.trackId()),
                tracks.findByCanvas(canvasId, 10, 0).stream().map(TimelineTrack::trackId).toList());
    }

    @Test
    void trackUpdatesRewriteTypeAndOrdinal() {
        TimelineTrack video = track(TimelineTrackType.VIDEO, 0);
        tracks.save(video);

        tracks.update(video.revised(TimelineTrackType.SUBTITLE, 4, NOW.plusSeconds(60)));

        TimelineTrack stored = tracks.findById(canvasId, video.trackId()).orElseThrow();
        assertEquals(TimelineTrackType.SUBTITLE, stored.trackType());
        assertEquals(4, stored.ordinal());
    }

    @Test
    void clipsRoundTripWithWaveformResolutionAndSubtitleText() {
        TimelineTrack video = track(TimelineTrackType.VIDEO, 0);
        TimelineTrack subtitle = track(TimelineTrackType.SUBTITLE, 1);
        tracks.save(video);
        tracks.save(subtitle);
        TimelineClip second = clip(video.trackId(), 2000L, 4000L, null);
        TimelineClip first = clip(video.trackId(), 0L, 2000L, null);
        TimelineClip caption = new TimelineClip(Id.generate(), subtitle.trackId(), null, 0L, 2000L, 0L,
                "Once upon a time", NOW, NOW);
        clips.save(second);
        clips.save(first);
        clips.save(caption);

        assertEquals(Optional.of(first), clips.findById(video.trackId(), first.clipId()));
        assertEquals(List.of(first.clipId(), second.clipId()),
                clips.findByTrack(video.trackId()).stream().map(TimelineClip::clipId).toList());
        assertEquals(3, clips.findByTrackIds(List.of(video.trackId(), subtitle.trackId())).size());
        assertEquals(List.of(), clips.findByTrackIds(List.of()));
        assertEquals("Once upon a time", clips.findByTrack(subtitle.trackId()).getFirst().subtitleText());
    }

    @Test
    void overlapDetectionUsesHalfOpenSpansAndSkipsTheEditedClip() {
        TimelineTrack video = track(TimelineTrackType.VIDEO, 0);
        tracks.save(video);
        TimelineClip clip = clip(video.trackId(), 1000L, 3000L, null);
        clips.save(clip);

        assertEquals(List.of(clip), clips.findOverlapping(video.trackId(), 2000L, 4000L, null));
        assertEquals(List.of(), clips.findOverlapping(video.trackId(), 3000L, 4000L, null));
        assertEquals(List.of(), clips.findOverlapping(video.trackId(), 2000L, 4000L, clip.clipId()));
    }

    @Test
    void clipUpdatesRewriteSpanOffsetAndAsset() {
        TimelineTrack video = track(TimelineTrackType.VIDEO, 0);
        tracks.save(video);
        TimelineClip clip = clip(video.trackId(), 0L, 1000L, null);
        clips.save(clip);
        Id assetId = seedAsset();

        clips.update(clip.revised(assetId, 500L, 2000L, 250L, null, NOW.plusSeconds(60)));

        TimelineClip stored = clips.findById(video.trackId(), clip.clipId()).orElseThrow();
        assertEquals(2000L, stored.endMs());
        assertEquals(250L, stored.offsetMs());
        assertEquals(assetId, stored.assetId());
    }

    @Test
    void deletingATrackCascadesItsClips() {
        TimelineTrack video = track(TimelineTrackType.VIDEO, 0);
        tracks.save(video);
        TimelineClip clip = clip(video.trackId(), 0L, 1000L, null);
        clips.save(clip);

        assertTrue(tracks.delete(canvasId, video.trackId()));

        assertTrue(tracks.findById(canvasId, video.trackId()).isEmpty());
        assertTrue(clips.findByTrack(video.trackId()).isEmpty());
    }

    private static Id seedCanvas() {
        Id seeded = Id.generate();
        jdbc.sql("insert into canvases (canvas_id, version, created_at, updated_at)"
                        + " values (:canvasId, 0, now(), now())")
                .param("canvasId", UUID.fromString(seeded.value()))
                .update();
        return seeded;
    }

    private static Id seedAsset() {
        Id seeded = Id.generate();
        jdbc.sql("""
                        insert into media_assets (asset_id, canvas_id, uri, mime_type, size_bytes, created_at)
                        values (:assetId, :canvasId, 's3://bucket/clip.mp4', 'video/mp4', 1024, now())
                        """)
                .param("assetId", UUID.fromString(seeded.value()))
                .param("canvasId", UUID.fromString(canvasId.value()))
                .update();
        return seeded;
    }

    private static TimelineTrack track(TimelineTrackType type, int ordinal) {
        return new TimelineTrack(Id.generate(), canvasId, type, ordinal, NOW, NOW);
    }

    private static TimelineClip clip(Id trackId, long startMs, long endMs, Id assetId) {
        return new TimelineClip(Id.generate(), trackId, assetId, startMs, endMs, 0L, null, NOW, NOW);
    }
}

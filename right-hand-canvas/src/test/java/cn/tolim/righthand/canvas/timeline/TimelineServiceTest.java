package cn.tolim.righthand.canvas.timeline;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.timeline.TimelineClip;
import cn.tolim.righthand.domain.timeline.TimelineClipRepository;
import cn.tolim.righthand.domain.timeline.TimelineTrack;
import cn.tolim.righthand.domain.timeline.TimelineTrackRepository;
import cn.tolim.righthand.domain.timeline.TimelineTrackType;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimelineServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");

    private final Canvases canvases = new Canvases();
    private final Clips clips = new Clips();
    private final Tracks tracks = new Tracks(clips);
    private final TimelineService service = new TimelineService(canvases, tracks, clips,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void createTrackAppendsAfterTheHighestOrdinal() {
        canvases.store(CANVAS_ID);

        TimelineTrack video = service.createTrack(CANVAS_ID, "video", null);
        TimelineTrack audio = service.createTrack(CANVAS_ID, "audio", 5);
        TimelineTrack subtitle = service.createTrack(CANVAS_ID, "subtitle", null);

        assertEquals(TimelineTrackType.VIDEO, video.trackType());
        assertEquals(0, video.ordinal());
        assertEquals(5, audio.ordinal());
        assertEquals(6, subtitle.ordinal());
        assertEquals(3, tracks.countByCanvas(CANVAS_ID));
    }

    @Test
    void createTrackRejectsUnknownCanvasesAndInvalidTypes() {
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, assertThrows(BizException.class,
                () -> service.createTrack(CANVAS_ID, "video", null)).errorCode());

        canvases.store(CANVAS_ID);
        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE, assertThrows(BizException.class,
                () -> service.createTrack(CANVAS_ID, "effect", null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.createTrack(CANVAS_ID, "video", -1)).errorCode());
    }

    @Test
    void listPagesTracksInOrdinalOrderWithTheirClips() {
        canvases.store(CANVAS_ID);
        TimelineTrack video = service.createTrack(CANVAS_ID, "video", null);
        TimelineTrack audio = service.createTrack(CANVAS_ID, "audio", null);
        service.addClip(CANVAS_ID, audio.trackId(), null, 0L, 2000L, null, null);
        service.addClip(CANVAS_ID, video.trackId(), null, 0L, 1000L, null, null);
        service.addClip(CANVAS_ID, video.trackId(), null, 1000L, 3000L, 500L, null);

        PageResponse<TimelineService.TrackDetail> page = service.list(CANVAS_ID, PageRequest.of(0, 10));

        assertEquals(2, page.total());
        assertEquals(List.of(video.trackId(), audio.trackId()),
                page.items().stream().map(detail -> detail.track().trackId()).toList());
        assertEquals(2, page.items().get(0).clips().size());
        assertEquals(1, page.items().get(1).clips().size());
    }

    @Test
    void clipsOnTheSameTrackMayNotOverlap() {
        canvases.store(CANVAS_ID);
        TimelineTrack video = service.createTrack(CANVAS_ID, "video", null);
        service.addClip(CANVAS_ID, video.trackId(), null, 1000L, 3000L, null, null);

        assertEquals(CommunalErrorCode.CONFLICT, assertThrows(BizException.class,
                () -> service.addClip(CANVAS_ID, video.trackId(), null, 2000L, 4000L, null, null))
                .errorCode());
        TimelineClip adjacent = service.addClip(CANVAS_ID, video.trackId(), null, 3000L, 5000L, null, null);
        assertEquals(3000L, adjacent.startMs());
    }

    @Test
    void updatingAClipExcludesItselfFromTheOverlapCheck() {
        canvases.store(CANVAS_ID);
        TimelineTrack video = service.createTrack(CANVAS_ID, "video", null);
        TimelineClip clip = service.addClip(CANVAS_ID, video.trackId(), null, 0L, 1000L, null, null);
        service.addClip(CANVAS_ID, video.trackId(), null, 2000L, 4000L, null, null);

        TimelineClip extended = service.updateClip(CANVAS_ID, video.trackId(), clip.clipId(), null, null, 1500L,
                null, null);
        assertEquals(1500L, extended.endMs());

        assertEquals(CommunalErrorCode.CONFLICT, assertThrows(BizException.class,
                () -> service.updateClip(CANVAS_ID, video.trackId(), clip.clipId(), null, null, 2500L, null,
                        null)).errorCode());
    }

    @Test
    void subtitleTracksRequireSubtitleTextAndOtherTracksRejectIt() {
        canvases.store(CANVAS_ID);
        TimelineTrack video = service.createTrack(CANVAS_ID, "video", null);
        TimelineTrack subtitle = service.createTrack(CANVAS_ID, "subtitle", null);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.addClip(CANVAS_ID, subtitle.trackId(), null, 0L, 1000L, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.addClip(CANVAS_ID, video.trackId(), null, 0L, 1000L, null, "hello")).errorCode());

        TimelineClip caption = service.addClip(CANVAS_ID, subtitle.trackId(), null, 0L, 1000L, null, "hello");
        assertEquals("hello", caption.subtitleText());
    }

    @Test
    void clipTimesMustBeOrderedAndTracksMustExist() {
        canvases.store(CANVAS_ID);
        TimelineTrack video = service.createTrack(CANVAS_ID, "video", null);
        TimelineTrack other = service.createTrack(CANVAS_ID, "video", null);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.addClip(CANVAS_ID, video.trackId(), null, 2000L, 2000L, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.addClip(CANVAS_ID, other.trackId(), null, 0L, 1000L, -1L, null)).errorCode());
        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.addClip(CANVAS_ID, Id.generate(), null, 0L, 1000L, null, null)).errorCode());
        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.deleteClip(CANVAS_ID, video.trackId(), Id.generate())).errorCode());
    }

    @Test
    void deleteTrackRemovesItsClips() {
        canvases.store(CANVAS_ID);
        TimelineTrack video = service.createTrack(CANVAS_ID, "video", null);
        service.addClip(CANVAS_ID, video.trackId(), null, 0L, 1000L, null, null);

        service.deleteTrack(CANVAS_ID, video.trackId());

        assertTrue(tracks.findById(CANVAS_ID, video.trackId()).isEmpty());
        assertTrue(clips.findByTrack(video.trackId()).isEmpty());
    }

    private static final class Canvases implements CanvasRepository {

        private final Map<Id, Canvas> stored = new LinkedHashMap<>();

        void store(Id canvasId) {
            stored.put(canvasId, new Canvas(canvasId, 0, List.of(), List.of()));
        }

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(stored.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(stored.values());
        }

        @Override
        public long count() {
            return stored.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            stored.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            stored.remove(canvasId);
        }
    }

    private static final class Tracks implements TimelineTrackRepository {

        private final Map<Id, TimelineTrack> stored = new LinkedHashMap<>();
        private final Clips clips;

        Tracks(Clips clips) {
            this.clips = clips;
        }

        @Override
        public void save(TimelineTrack track) {
            stored.put(track.trackId(), track);
        }

        @Override
        public void update(TimelineTrack track) {
            stored.put(track.trackId(), track);
        }

        @Override
        public Optional<TimelineTrack> findById(Id canvasId, Id trackId) {
            return Optional.ofNullable(stored.get(trackId)).filter(track -> track.canvasId().equals(canvasId));
        }

        @Override
        public List<TimelineTrack> findByCanvas(Id canvasId, int limit, int offset) {
            return stored.values().stream()
                    .filter(track -> track.canvasId().equals(canvasId))
                    .sorted(Comparator.comparingInt(TimelineTrack::ordinal))
                    .skip(offset)
                    .limit(limit)
                    .toList();
        }

        @Override
        public long countByCanvas(Id canvasId) {
            return stored.values().stream().filter(track -> track.canvasId().equals(canvasId)).count();
        }

        @Override
        public int maxOrdinal(Id canvasId) {
            return stored.values().stream()
                    .filter(track -> track.canvasId().equals(canvasId))
                    .mapToInt(TimelineTrack::ordinal)
                    .max()
                    .orElse(-1);
        }

        @Override
        public boolean delete(Id canvasId, Id trackId) {
            return findById(canvasId, trackId).map(found -> {
                stored.remove(trackId);
                clips.deleteByTrack(trackId);
                return true;
            }).orElse(false);
        }
    }

    private static final class Clips implements TimelineClipRepository {

        private final List<TimelineClip> stored = new ArrayList<>();

        @Override
        public void save(TimelineClip clip) {
            stored.add(clip);
        }

        @Override
        public void update(TimelineClip clip) {
            stored.replaceAll(existing -> existing.clipId().equals(clip.clipId()) ? clip : existing);
        }

        @Override
        public Optional<TimelineClip> findById(Id trackId, Id clipId) {
            return stored.stream()
                    .filter(clip -> clip.trackId().equals(trackId) && clip.clipId().equals(clipId))
                    .findFirst();
        }

        @Override
        public List<TimelineClip> findByTrack(Id trackId) {
            return stored.stream()
                    .filter(clip -> clip.trackId().equals(trackId))
                    .sorted(Comparator.comparingLong(TimelineClip::startMs))
                    .toList();
        }

        @Override
        public List<TimelineClip> findByTrackIds(List<Id> trackIds) {
            return stored.stream()
                    .filter(clip -> trackIds.contains(clip.trackId()))
                    .sorted(Comparator.comparingLong(TimelineClip::startMs))
                    .toList();
        }

        @Override
        public List<TimelineClip> findOverlapping(Id trackId, long startMs, long endMs, Id excludedClipId) {
            return stored.stream()
                    .filter(clip -> clip.trackId().equals(trackId))
                    .filter(clip -> excludedClipId == null || !clip.clipId().equals(excludedClipId))
                    .filter(clip -> clip.startMs() < endMs && clip.endMs() > startMs)
                    .toList();
        }

        @Override
        public boolean delete(Id trackId, Id clipId) {
            return stored.removeIf(clip -> clip.trackId().equals(trackId) && clip.clipId().equals(clipId));
        }

        void deleteByTrack(Id trackId) {
            stored.removeIf(clip -> clip.trackId().equals(trackId));
        }
    }
}

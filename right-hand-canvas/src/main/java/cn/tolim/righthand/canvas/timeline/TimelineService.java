package cn.tolim.righthand.canvas.timeline;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.timeline.TimelineClip;
import cn.tolim.righthand.domain.timeline.TimelineClipRepository;
import cn.tolim.righthand.domain.timeline.TimelineTrack;
import cn.tolim.righthand.domain.timeline.TimelineTrackRepository;
import cn.tolim.righthand.domain.timeline.TimelineTrackType;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class TimelineService {

    private final CanvasRepository canvasRepository;
    private final TimelineTrackRepository trackRepository;
    private final TimelineClipRepository clipRepository;
    private final Clock clock;

    public TimelineService(CanvasRepository canvasRepository, TimelineTrackRepository trackRepository,
                           TimelineClipRepository clipRepository, Clock clock) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.trackRepository = Validate.notNull(trackRepository, "trackRepository");
        this.clipRepository = Validate.notNull(clipRepository, "clipRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public PageResponse<TrackDetail> list(Id canvasId, PageRequest page) {
        Validate.notNull(page, "page");
        requireCanvas(canvasId);
        List<TimelineTrack> tracks = trackRepository.findByCanvas(canvasId, page.size(), (int) page.offset());
        Map<Id, List<TimelineClip>> clipsByTrack = clipRepository
                .findByTrackIds(tracks.stream().map(TimelineTrack::trackId).toList()).stream()
                .collect(Collectors.groupingBy(TimelineClip::trackId));
        List<TrackDetail> items = tracks.stream()
                .map(track -> new TrackDetail(track, clipsByTrack.getOrDefault(track.trackId(), List.of())))
                .toList();
        return PageResponse.of(items, trackRepository.countByCanvas(canvasId), page);
    }

    public TrackDetail findTrack(Id canvasId, Id trackId) {
        TimelineTrack track = requireTrack(canvasId, trackId);
        return new TrackDetail(track, clipRepository.findByTrack(trackId));
    }

    public TimelineTrack createTrack(Id canvasId, String trackType, Integer ordinal) {
        requireCanvas(canvasId);
        TimelineTrackType resolvedType = TimelineTrackType.fromWire(Validate.notBlank(trackType, "trackType"));
        Instant now = clock.instant();
        int resolvedOrdinal = ordinal == null ? trackRepository.maxOrdinal(canvasId) + 1 : ordinal;
        TimelineTrack track = new TimelineTrack(Id.generate(), canvasId, resolvedType, resolvedOrdinal, now, now);
        trackRepository.save(track);
        return track;
    }

    public TrackDetail updateTrack(Id canvasId, Id trackId, String trackType, Integer ordinal) {
        TimelineTrack track = requireTrack(canvasId, trackId);
        TimelineTrackType resolvedType = trackType == null ? track.trackType()
                : TimelineTrackType.fromWire(trackType);
        int resolvedOrdinal = ordinal == null ? track.ordinal() : ordinal;
        TimelineTrack updated = track.revised(resolvedType, resolvedOrdinal, clock.instant());
        trackRepository.update(updated);
        return new TrackDetail(updated, clipRepository.findByTrack(trackId));
    }

    public void deleteTrack(Id canvasId, Id trackId) {
        requireTrack(canvasId, trackId);
        if (!trackRepository.delete(canvasId, trackId)) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, trackId.value());
        }
    }

    public TimelineClip addClip(Id canvasId, Id trackId, Id assetId, long startMs, long endMs, Long offsetMs,
                                String subtitleText) {
        TimelineTrack track = requireTrack(canvasId, trackId);
        requireSubtitleShape(track, subtitleText);
        Instant now = clock.instant();
        TimelineClip clip = new TimelineClip(Id.generate(), trackId, assetId, startMs, endMs,
                offsetMs == null ? 0 : offsetMs, subtitleText, now, now);
        requireNoOverlap(clip);
        clipRepository.save(clip);
        return clip;
    }

    public TimelineClip updateClip(Id canvasId, Id trackId, Id clipId, Id assetId, Long startMs, Long endMs,
                                   Long offsetMs, String subtitleText) {
        TimelineTrack track = requireTrack(canvasId, trackId);
        TimelineClip clip = clipRepository.findById(trackId, clipId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, clipId.value()));
        TimelineClip merged = clip.revised(assetId == null ? clip.assetId() : assetId,
                startMs == null ? clip.startMs() : startMs,
                endMs == null ? clip.endMs() : endMs,
                offsetMs == null ? clip.offsetMs() : offsetMs,
                subtitleText == null ? clip.subtitleText() : subtitleText,
                clock.instant());
        requireSubtitleShape(track, merged.subtitleText());
        requireNoOverlap(merged);
        clipRepository.update(merged);
        return merged;
    }

    public void deleteClip(Id canvasId, Id trackId, Id clipId) {
        requireTrack(canvasId, trackId);
        if (!clipRepository.delete(trackId, clipId)) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, clipId.value());
        }
    }

    private void requireNoOverlap(TimelineClip clip) {
        List<TimelineClip> overlapping = clipRepository.findOverlapping(clip.trackId(), clip.startMs(),
                clip.endMs(), clip.clipId());
        Validate.isTrue(overlapping.isEmpty(), CommunalErrorCode.CONFLICT, clip.trackId().value());
    }

    private static void requireSubtitleShape(TimelineTrack track, String subtitleText) {
        boolean subtitleTrack = track.trackType() == TimelineTrackType.SUBTITLE;
        Validate.isTrue(subtitleTrack == (subtitleText != null), CommunalErrorCode.INVALID_ARGUMENT,
                "subtitleText");
    }

    private Canvas requireCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        return canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvasId.value()));
    }

    private TimelineTrack requireTrack(Id canvasId, Id trackId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(trackId, "trackId");
        return trackRepository.findById(canvasId, trackId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, trackId.value()));
    }

    public record TrackDetail(TimelineTrack track, List<TimelineClip> clips) {

        public TrackDetail {
            Validate.notNull(track, "track");
            clips = List.copyOf(Validate.notNull(clips, "clips"));
        }
    }
}

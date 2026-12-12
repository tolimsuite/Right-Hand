package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.timeline.TimelineClip;
import cn.tolim.righthand.domain.timeline.TimelineTrack;

import java.util.List;

public record TimelineTrackView(String trackId, String canvasId, String trackType, int ordinal,
                                List<TimelineClipView> clips, String createdAt, String updatedAt) {

    public static TimelineTrackView of(TimelineTrack track, List<TimelineClip> clips) {
        return new TimelineTrackView(track.trackId().value(), track.canvasId().value(),
                track.trackType().wireValue(), track.ordinal(),
                clips.stream().map(TimelineClipView::of).toList(),
                track.createdAt().toString(), track.updatedAt().toString());
    }
}

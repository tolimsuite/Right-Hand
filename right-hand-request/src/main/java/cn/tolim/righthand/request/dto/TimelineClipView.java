package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.timeline.TimelineClip;

public record TimelineClipView(String clipId, String trackId, String assetId, long startMs, long endMs,
                               long offsetMs, String subtitleText, String createdAt, String updatedAt) {

    public static TimelineClipView of(TimelineClip clip) {
        return new TimelineClipView(clip.clipId().value(), clip.trackId().value(),
                clip.assetId() == null ? null : clip.assetId().value(), clip.startMs(), clip.endMs(),
                clip.offsetMs(), clip.subtitleText(), clip.createdAt().toString(), clip.updatedAt().toString());
    }
}

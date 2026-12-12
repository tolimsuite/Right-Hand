package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.timeline.TimelineClip;
import cn.tolim.righthand.domain.timeline.TimelineClipRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

final class InMemoryTimelineClipStore implements TimelineClipRepository {

    private final List<TimelineClip> clips = new ArrayList<>();

    @Override
    public void save(TimelineClip clip) {
        clips.add(clip);
    }

    @Override
    public void update(TimelineClip clip) {
        clips.replaceAll(existing -> existing.clipId().equals(clip.clipId()) ? clip : existing);
    }

    @Override
    public Optional<TimelineClip> findById(Id trackId, Id clipId) {
        return clips.stream()
                .filter(clip -> clip.trackId().equals(trackId) && clip.clipId().equals(clipId))
                .findFirst();
    }

    @Override
    public List<TimelineClip> findByTrack(Id trackId) {
        return clips.stream()
                .filter(clip -> clip.trackId().equals(trackId))
                .sorted(Comparator.comparingLong(TimelineClip::startMs))
                .toList();
    }

    @Override
    public List<TimelineClip> findByTrackIds(List<Id> trackIds) {
        return clips.stream()
                .filter(clip -> trackIds.contains(clip.trackId()))
                .sorted(Comparator.comparingLong(TimelineClip::startMs))
                .toList();
    }

    @Override
    public List<TimelineClip> findOverlapping(Id trackId, long startMs, long endMs, Id excludedClipId) {
        return clips.stream()
                .filter(clip -> clip.trackId().equals(trackId))
                .filter(clip -> excludedClipId == null || !clip.clipId().equals(excludedClipId))
                .filter(clip -> clip.startMs() < endMs && clip.endMs() > startMs)
                .toList();
    }

    @Override
    public boolean delete(Id trackId, Id clipId) {
        return clips.removeIf(clip -> clip.trackId().equals(trackId) && clip.clipId().equals(clipId));
    }

    void deleteByTrack(Id trackId) {
        clips.removeIf(clip -> clip.trackId().equals(trackId));
    }
}

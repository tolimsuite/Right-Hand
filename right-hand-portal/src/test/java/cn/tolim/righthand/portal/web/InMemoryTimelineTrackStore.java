package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.timeline.TimelineTrack;
import cn.tolim.righthand.domain.timeline.TimelineTrackRepository;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class InMemoryTimelineTrackStore implements TimelineTrackRepository {

    private final Map<Id, TimelineTrack> tracks = new LinkedHashMap<>();

    @Override
    public void save(TimelineTrack track) {
        tracks.put(track.trackId(), track);
    }

    @Override
    public void update(TimelineTrack track) {
        tracks.put(track.trackId(), track);
    }

    @Override
    public Optional<TimelineTrack> findById(Id canvasId, Id trackId) {
        return Optional.ofNullable(tracks.get(trackId)).filter(track -> track.canvasId().equals(canvasId));
    }

    @Override
    public List<TimelineTrack> findByCanvas(Id canvasId, int limit, int offset) {
        return tracks.values().stream()
                .filter(track -> track.canvasId().equals(canvasId))
                .sorted(Comparator.comparingInt(TimelineTrack::ordinal)
                        .thenComparing(track -> track.trackId().value()))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public long countByCanvas(Id canvasId) {
        return tracks.values().stream().filter(track -> track.canvasId().equals(canvasId)).count();
    }

    @Override
    public int maxOrdinal(Id canvasId) {
        return tracks.values().stream()
                .filter(track -> track.canvasId().equals(canvasId))
                .mapToInt(TimelineTrack::ordinal)
                .max()
                .orElse(-1);
    }

    @Override
    public boolean delete(Id canvasId, Id trackId) {
        return findById(canvasId, trackId).map(found -> {
            tracks.remove(trackId);
            return true;
        }).orElse(false);
    }
}

package cn.tolim.righthand.domain.timeline;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface TimelineTrackRepository {

    void save(TimelineTrack track);

    void update(TimelineTrack track);

    Optional<TimelineTrack> findById(Id canvasId, Id trackId);

    List<TimelineTrack> findByCanvas(Id canvasId, int limit, int offset);

    long countByCanvas(Id canvasId);

    int maxOrdinal(Id canvasId);

    boolean delete(Id canvasId, Id trackId);
}

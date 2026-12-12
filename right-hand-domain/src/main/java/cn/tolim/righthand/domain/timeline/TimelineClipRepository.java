package cn.tolim.righthand.domain.timeline;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface TimelineClipRepository {

    void save(TimelineClip clip);

    void update(TimelineClip clip);

    Optional<TimelineClip> findById(Id trackId, Id clipId);

    List<TimelineClip> findByTrack(Id trackId);

    List<TimelineClip> findByTrackIds(List<Id> trackIds);

    List<TimelineClip> findOverlapping(Id trackId, long startMs, long endMs, Id excludedClipId);

    boolean delete(Id trackId, Id clipId);
}

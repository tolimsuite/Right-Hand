package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.time.Instant;
import java.util.List;

public interface CanvasPresenceRepository {

    void touch(Id canvasId, CanvasParticipant participant, Instant expiresAt);

    List<CanvasParticipant> active(Id canvasId, Instant now);

    boolean remove(Id canvasId, String participantId);
}

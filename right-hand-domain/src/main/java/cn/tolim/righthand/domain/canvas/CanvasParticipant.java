package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.List;

public record CanvasParticipant(CanvasParticipantUpdate update, Instant lastSeenAt) {

    public CanvasParticipant {
        Validate.notNull(update, "update");
        Validate.notNull(lastSeenAt, "lastSeenAt");
    }

    public String participantId() {
        return update.participantId();
    }

    public String displayName() {
        return update.displayName();
    }

    public CanvasCursor cursor() {
        return update.cursor();
    }

    public List<Id> selectedNodeIds() {
        return update.selectedNodeIds();
    }
}

package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.canvas.CanvasParticipant;

import java.util.List;

public record PresenceView(String participantId, String displayName, Double cursorX, Double cursorY,
                           List<String> selectedNodeIds, String lastSeenAt) {

    public static PresenceView of(CanvasParticipant participant) {
        return new PresenceView(participant.participantId(), participant.displayName(),
                participant.cursor() == null ? null : participant.cursor().x(),
                participant.cursor() == null ? null : participant.cursor().y(),
                participant.selectedNodeIds().stream().map(nodeId -> nodeId.value()).toList(),
                participant.lastSeenAt().toString());
    }
}

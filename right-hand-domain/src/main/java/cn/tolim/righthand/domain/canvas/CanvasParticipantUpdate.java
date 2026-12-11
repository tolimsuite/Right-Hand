package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record CanvasParticipantUpdate(String participantId, String displayName, CanvasCursor cursor,
                                      List<Id> selectedNodeIds) {

    public static final int MAX_PARTICIPANT_ID_LENGTH = 128;
    public static final int MAX_DISPLAY_NAME_LENGTH = 80;
    public static final int MAX_SELECTED_NODES = 32;

    public CanvasParticipantUpdate {
        Validate.notBlank(participantId, "participantId");
        Validate.lengthBetween(participantId, "participantId", 1, MAX_PARTICIPANT_ID_LENGTH);
        if (displayName != null) {
            Validate.lengthBetween(displayName, "displayName", 1, MAX_DISPLAY_NAME_LENGTH);
        }
        selectedNodeIds = selectedNodeIds == null ? List.of() : List.copyOf(selectedNodeIds);
        Validate.isTrue(selectedNodeIds.size() <= MAX_SELECTED_NODES,
                CommunalErrorCode.INVALID_ARGUMENT, "selectedNodeIds");
    }
}

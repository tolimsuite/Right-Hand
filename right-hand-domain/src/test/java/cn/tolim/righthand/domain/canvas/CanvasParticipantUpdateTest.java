package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasParticipantUpdateTest {

    @Test
    void defaultsTheSelectionToAnEmptyList() {
        CanvasParticipantUpdate update = new CanvasParticipantUpdate("participant-1", "Ada", null, null);

        assertEquals(List.of(), update.selectedNodeIds());
        assertNull(update.cursor());
        assertEquals("Ada", update.displayName());
    }

    @Test
    void copiesTheSelection() {
        List<Id> selected = new ArrayList<>(List.of(Id.generate()));
        CanvasParticipantUpdate update = new CanvasParticipantUpdate("participant-1", null, null, selected);
        selected.clear();

        assertEquals(1, update.selectedNodeIds().size());
    }

    @Test
    void rejectsMissingOrOverlongIdentifiers() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasParticipantUpdate(null, null, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasParticipantUpdate(" ", null, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasParticipantUpdate("p".repeat(129), null, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasParticipantUpdate("participant-1", "", null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasParticipantUpdate("participant-1", "n".repeat(81), null, null)).errorCode());
    }

    @Test
    void rejectsASelectionBeyondTheLimit() {
        List<Id> tooMany = IntStream.rangeClosed(0, CanvasParticipantUpdate.MAX_SELECTED_NODES)
                .mapToObj(index -> Id.generate())
                .toList();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasParticipantUpdate("participant-1", null, null, tooMany)).errorCode());
        assertTrue(new CanvasParticipantUpdate("participant-1", null, null,
                tooMany.subList(0, CanvasParticipantUpdate.MAX_SELECTED_NODES)).selectedNodeIds().size()
                == CanvasParticipantUpdate.MAX_SELECTED_NODES);
    }
}

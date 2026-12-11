package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasDocumentTest {

    @Test
    void emptyCarriesTheDefaultViewport() {
        CanvasDocument document = CanvasDocument.empty();

        assertNull(document.title());
        assertEquals(Map.of("x", 0, "y", 0, "zoom", 1), document.viewport());
    }

    @Test
    void keepsTitleAndCopiesViewport() {
        CanvasDocument document = new CanvasDocument("Board", Map.of("x", 10, "y", 20, "zoom", 2));

        assertEquals("Board", document.title());
        assertEquals(Map.of("x", 10, "y", 20, "zoom", 2), document.viewport());
    }

    @Test
    void rejectsBlankTitle() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasDocument("", Map.of())).errorCode());
    }

    @Test
    void rejectsOverlongTitle() {
        String tooLong = "t".repeat(CanvasDocument.MAX_TITLE_LENGTH + 1);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasDocument(tooLong, Map.of())).errorCode());
    }

    @Test
    void rejectsMissingViewport() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasDocument("Board", null)).errorCode());
    }
}

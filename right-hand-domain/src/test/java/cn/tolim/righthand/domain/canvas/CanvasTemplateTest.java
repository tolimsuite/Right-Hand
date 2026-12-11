package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasTemplateTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void keepsTheMetadataAndSnapshot() {
        Id templateId = Id.generate();
        Canvas snapshot = new Canvas(templateId, 0, List.of(), List.of());
        CanvasDocument document = new CanvasDocument("Board", Map.of("x", 0, "y", 0, "zoom", 1));

        CanvasTemplate template = new CanvasTemplate(templateId, "Starter", "A starter board", "general",
                snapshot, document, CREATED_AT);

        assertEquals("Starter", template.name());
        assertEquals("A starter board", template.description());
        assertEquals("general", template.category());
        assertEquals(snapshot, template.snapshot());
        assertEquals(document, template.document());
        assertEquals(CREATED_AT, template.createdAt());
    }

    @Test
    void acceptsAnOptionalDescriptionAndCategory() {
        CanvasTemplate template = new CanvasTemplate(Id.generate(), "Starter", null, null,
                new Canvas(Id.generate(), 0, List.of(), List.of()), CanvasDocument.empty(), CREATED_AT);

        assertNull(template.description());
        assertNull(template.category());
    }

    @Test
    void rejectsMissingMandatoryFields() {
        Id templateId = Id.generate();
        Canvas snapshot = new Canvas(templateId, 0, List.of(), List.of());
        CanvasDocument document = CanvasDocument.empty();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasTemplate(null, "Starter", null, null, snapshot, document, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasTemplate(templateId, " ", null, null, snapshot, document, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasTemplate(templateId, "Starter", null, null, null, document, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasTemplate(templateId, "Starter", null, null, snapshot, null, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasTemplate(templateId, "Starter", null, null, snapshot, document, null)).errorCode());
    }

    @Test
    void rejectsOverlongOptionalText() {
        Id templateId = Id.generate();
        Canvas snapshot = new Canvas(templateId, 0, List.of(), List.of());
        CanvasDocument document = CanvasDocument.empty();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasTemplate(templateId, "n".repeat(121), null, null, snapshot, document,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasTemplate(templateId, "Starter", "", null, snapshot, document, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasTemplate(templateId, "Starter", "d".repeat(2001), null, snapshot, document,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasTemplate(templateId, "Starter", null, "c".repeat(65), snapshot, document,
                        CREATED_AT)).errorCode());
    }
}

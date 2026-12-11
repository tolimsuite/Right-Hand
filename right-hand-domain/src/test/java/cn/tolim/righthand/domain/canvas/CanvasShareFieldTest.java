package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasShareFieldTest {

    @Test
    void exposesTheFourAllowedWireValuesInOrder() {
        assertEquals(List.of("title", "viewport", "nodes", "edges"),
                CanvasShareField.all().stream().map(CanvasShareField::wireValue).toList());
    }

    @Test
    void resolvesEachWireValue() {
        for (CanvasShareField field : CanvasShareField.values()) {
            assertEquals(field, CanvasShareField.fromWire(field.wireValue()));
        }
    }

    @Test
    void rejectsAnUnknownWireValue() {
        BizException exception = assertThrows(BizException.class, () -> CanvasShareField.fromWire("annotations"));

        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE, exception.errorCode());
        assertEquals(List.of("annotations"), exception.arguments());
    }

    @Test
    void allCoversEveryValueAndIsImmutable() {
        Set<CanvasShareField> all = CanvasShareField.all();

        assertEquals(CanvasShareField.values().length, all.size());
        assertTrue(all.containsAll(Set.of(CanvasShareField.TITLE, CanvasShareField.VIEWPORT,
                CanvasShareField.NODES, CanvasShareField.EDGES)));
        assertThrows(UnsupportedOperationException.class, () -> all.add(CanvasShareField.TITLE));
        assertFalse(all.isEmpty());
    }
}

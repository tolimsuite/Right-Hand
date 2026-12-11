package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OperationTest {

    private static Operation operation(String type) {
        return new Operation(Id.generate(), Id.generate(), type,
                new OperationTarget(Id.generate(), null), Map.of("shape", "rect"),
                MutationId.of("task-1-op-1"), 3);
    }

    @Test
    void buildsContractShapedOperation() {
        Operation operation = operation("element.add");
        assertEquals("element.add", operation.type());
        assertEquals(3, operation.canvasVersion());
        assertEquals("rect", operation.params().get("shape"));
    }

    @Test
    void rejectsTypeOutsideDomainActionPattern() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> operation("Element.Add")).errorCode());
        assertThrows(BizException.class, () -> operation("elementadd"));
    }

    @Test
    void rejectsNegativeCanvasVersion() {
        assertThrows(BizException.class, () -> new Operation(Id.generate(), Id.generate(), "element.add",
                new OperationTarget(Id.generate(), null), Map.of(), MutationId.of("task-1-op-1"), -1));
    }
}

package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OperationTest {

    private static Operation operation(String type) {
        return new Operation(Id.generate(), Id.generate(), type,
                new OperationTarget(Id.generate(), null), Map.of("shape", "rect"), null,
                MutationId.of("task-1-op-1"), 3);
    }

    @Test
    void buildsContractShapedOperation() {
        Operation operation = operation("element.add");
        assertEquals("element.add", operation.type());
        assertEquals(3, operation.canvasVersion());
        assertEquals("rect", operation.params().get("shape"));
        assertNull(operation.preconditions());
    }

    @Test
    void carriesOptionalPreconditions() {
        FieldPrecondition field = new FieldPrecondition("content.text", "hello");
        OperationPreconditions preconditions = new OperationPreconditions(null, List.of(field));
        Operation operation = new Operation(Id.generate(), Id.generate(), "element.update",
                new OperationTarget(Id.generate(), Id.generate()), Map.of(), preconditions,
                MutationId.of("task-1-op-1"), 3);
        assertEquals(preconditions, operation.preconditions());
        assertEquals(field, new FieldPrecondition("content.text", "hello"));
        assertEquals(field.hashCode(), new FieldPrecondition("content.text", "hello").hashCode());
        assertFalse(field.toString().isBlank());
        assertEquals(new OperationPreconditions(null, List.of(field)).hashCode(), preconditions.hashCode());
        assertEquals(new OperationPreconditions("abc", null), new OperationPreconditions("abc", null));
        assertFalse(new OperationPreconditions("abc", null).toString().isBlank());
    }

    @Test
    void rejectsInvalidPreconditions() {
        assertThrows(BizException.class, () -> new FieldPrecondition("bad path", "x"));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new OperationPreconditions(null, List.of())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new OperationPreconditions("abc", List.of())).errorCode());
        assertThrows(BizException.class, () -> new OperationPreconditions(" ", null));
        assertThrows(BizException.class, () -> new OperationPreconditions(null, null));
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
                new OperationTarget(Id.generate(), null), Map.of(), null,
                MutationId.of("task-1-op-1"), -1));
    }
}

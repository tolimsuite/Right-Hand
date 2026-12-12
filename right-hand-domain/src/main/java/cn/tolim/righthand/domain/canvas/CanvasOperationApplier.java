package cn.tolim.righthand.domain.canvas;

import java.util.List;

public interface CanvasOperationApplier {

    ApplyResult apply(List<Operation> operations);

    // Callers that act for an interactive editor add lease enforcement; background appliers stay lease free.
    default ApplyResult apply(List<Operation> operations, String editor) {
        return apply(operations);
    }
}

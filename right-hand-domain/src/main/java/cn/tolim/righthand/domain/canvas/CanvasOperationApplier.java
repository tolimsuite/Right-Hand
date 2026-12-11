package cn.tolim.righthand.domain.canvas;

import java.util.List;

public interface CanvasOperationApplier {

    ApplyResult apply(List<Operation> operations);
}

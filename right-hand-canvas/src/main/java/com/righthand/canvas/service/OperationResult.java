package com.righthand.canvas.service;

import java.util.List;

public record OperationResult(
        long workspaceId,
        long revision,
        long eventSeq,
        String operationId,
        List<CanvasObjectView> objects) {
    public OperationResult {
        objects = List.copyOf(objects);
    }
}

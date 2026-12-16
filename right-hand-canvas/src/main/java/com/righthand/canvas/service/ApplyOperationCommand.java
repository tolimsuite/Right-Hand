package com.righthand.canvas.service;

import java.util.List;

public record ApplyOperationCommand(String operationId, List<CanvasMutation> mutations) {
    public ApplyOperationCommand {
        mutations = mutations == null ? List.of() : List.copyOf(mutations);
    }
}

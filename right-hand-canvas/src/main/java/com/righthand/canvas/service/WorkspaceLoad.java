package com.righthand.canvas.service;

import java.util.List;

public record WorkspaceLoad(
        long workspaceId,
        long projectId,
        String title,
        long revision,
        long eventSeq,
        List<CanvasObjectView> objects) {
    public WorkspaceLoad {
        objects = List.copyOf(objects);
    }
}

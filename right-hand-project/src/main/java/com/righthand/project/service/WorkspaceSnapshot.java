package com.righthand.project.service;

public record WorkspaceSnapshot(
        long id,
        long projectId,
        String title,
        long revision,
        long eventSeq) {
}

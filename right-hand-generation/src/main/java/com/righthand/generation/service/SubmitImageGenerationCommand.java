package com.righthand.generation.service;

public record SubmitImageGenerationCommand(
        String modelCode,
        String prompt,
        String size,
        String idempotencyKey,
        Long workspaceId,
        String nodeId) {
    public SubmitImageGenerationCommand(String modelCode, String prompt, String size, String idempotencyKey) {
        this(modelCode, prompt, size, idempotencyKey, null, null);
    }
}

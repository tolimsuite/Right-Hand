package com.righthand.generation.service;

import com.righthand.identity.domain.LocalPrincipal;

public interface ImageGenerationTargetGuard {
    GenerationTarget requireTarget(long workspaceId, String nodeId, LocalPrincipal actor);
}

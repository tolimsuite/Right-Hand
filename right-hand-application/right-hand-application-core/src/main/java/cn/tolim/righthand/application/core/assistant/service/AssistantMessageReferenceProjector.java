package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.scope.ResolvedContextRef;

public interface AssistantMessageReferenceProjector {
    boolean supports(String kind);

    Snapshot snapshot(Long userId, ResolvedContextRef frozen);

    Projection project(Long userId, AssistantRequests.ContextRef frozen, ResolvedContextRef current, Snapshot snapshot);

    record Snapshot(String mediaKind, Long previewResourceId, String previewContentHash) {}

    record Projection(String mediaKind, String previewUrl) {}
}

package cn.tolim.righthand.application.core.assistant.scope;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;

public interface RuntimeScopeAccess {
    boolean supports(String kind);

    ResolvedContextRef resolvePinned(Long userId, AssistantRequests.ContextRef contextRef);

    ResolvedContextRef resolveCurrent(Long userId, AssistantRequests.ContextRef contextIdentity);
}

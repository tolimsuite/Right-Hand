package cn.tolim.righthand.application.core.assistant.scope;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;

public record ResolvedContextRef(AssistantRequests.ContextRef contextRef, String contentRef, String access) {}

package cn.tolim.righthand.application.core.assistant.effect;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.vo.AssistantTargetViews;

public record AssistantTargetEffectProjection(
        String effectKind,
        AssistantTargetViews.TargetRef resultTargetRef,
        AssistantRequests.ContextRef targetIdentity) {}

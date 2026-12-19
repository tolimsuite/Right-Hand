package cn.tolim.righthand.application.core.assistant.effect;

import java.util.Set;

public interface AssistantRuntimeToolEffectProjector {
    Set<String> supportedToolCodes();

    AssistantTargetEffectProjection project(VerifiedRuntimeToolEffect effect);
}

package cn.tolim.righthand.application.core.runtime.assistant.execution;

import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import java.util.List;
import java.util.Set;

public interface AssistantTargetWriteCompletionVerifier {
    Set<String> supportedToolCodes();

    void requireCurrentWrite(VerifiedRuntimeToolEffect effect);

    default void requireCompletedWrites(List<VerifiedRuntimeToolEffect> effects) {
        effects.forEach(this::requireCurrentWrite);
    }
}

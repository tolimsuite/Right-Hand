package cn.tolim.righthand.application.core.assistant.scope;

import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import java.util.List;

public interface AssistantContextProgression {
    boolean supports(RightHandAssistantSession session);

    Progressed resolvePinned(
            Long userId, RightHandAssistantSession session, RightHandRuntimeRun run, String authorityManifestJson);

    default boolean matchesExpectedRevisions(
            Long userId,
            RightHandAssistantSession session,
            RightHandRuntimeRun run,
            com.alibaba.fastjson2.JSONArray observed,
            String executionManifestJson) {
        return false;
    }

    record Progressed(List<ResolvedContextRef> authorityRefs, List<ResolvedContextRef> executionRefs) {}
}

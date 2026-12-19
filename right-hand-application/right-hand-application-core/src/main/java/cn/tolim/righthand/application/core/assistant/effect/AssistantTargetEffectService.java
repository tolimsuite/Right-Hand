package cn.tolim.righthand.application.core.assistant.effect;

import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeArtifact;
import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.vo.AssistantTargetViews;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import java.util.List;
import java.util.Map;

public interface AssistantTargetEffectService {
    Map<Long, List<AssistantTargetViews.TargetEffect>> projectSteps(
            Long userId,
            RightHandAssistantSession session,
            RightHandRuntimeRun run,
            List<RightHandRuntimeRunStep> steps);

    Map<Long, AssistantTargetViews.TargetEffect> projectArtifacts(
            Long userId, RightHandAssistantSession session, List<RightHandRuntimeArtifact> artifacts);

    Map<Long, AssistantTargetViews.TargetEffect> projectArtifacts(
            Long userId, List<RightHandRuntimeArtifact> artifacts);

    AssistantTargetViews.TargetEffect projectArtifact(Long userId, RightHandRuntimeArtifact artifact);

    AssistantTargetViews.EffectResolved resolve(Long userId, AssistantRequests.EffectResolve request);
}

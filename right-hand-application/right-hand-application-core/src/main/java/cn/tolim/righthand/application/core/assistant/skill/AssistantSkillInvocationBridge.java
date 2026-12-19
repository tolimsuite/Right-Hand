package cn.tolim.righthand.application.core.assistant.skill;

import cn.tolim.righthand.application.core.skill.vo.SkillInvocationVO;

public interface AssistantSkillInvocationBridge {
    SkillInvocationVO invokeFixedVersion(AssistantFixedSkillInvocation request, Long userId, String operator);

    SkillInvocationVO findByAssistantIdentity(
            Long assistantRuntimeRunId,
            Long assistantParentStepId,
            String assistantOuterStableStepKey,
            Integer assistantAttemptNo,
            Long userId);

    SkillInvocationVO reconcileStoppedInvocation(
            Long assistantRuntimeRunId,
            Long assistantParentStepId,
            String assistantOuterStableStepKey,
            Integer assistantAttemptNo,
            Long userId,
            String operator);
}

package cn.tolim.righthand.application.core.assistant.skill;

import cn.tolim.righthand.application.core.media.admission.MediaSubmissionNotEnteredException;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.skill.executor.SkillExecutionContext;

public interface AssistantSkillBillingBridge {
    MediaTextGenerateRequest quoteReserveAndAttach(SkillExecutionContext context, MediaTextGenerateRequest request);

    boolean releaseNotEntered(SkillExecutionContext context, MediaSubmissionNotEnteredException notEntered);
}

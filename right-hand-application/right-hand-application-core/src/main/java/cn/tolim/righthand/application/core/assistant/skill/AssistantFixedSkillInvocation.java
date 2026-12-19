package cn.tolim.righthand.application.core.assistant.skill;

import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;
import cn.tolim.righthand.application.core.skill.dto.SkillInvocationRequests;
import lombok.Data;

@Data
public class AssistantFixedSkillInvocation {
    private SkillInvocationRequests.InvokeRequest invocation;
    private AssistantSkillBudgetEnvelope budgetEnvelope;
    private Boolean methodOnly;
    private RuntimeLease runLease;
    private RuntimeLease stepLease;
}

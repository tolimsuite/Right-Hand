package cn.tolim.righthand.application.core.skill.executor;

import cn.tolim.righthand.application.core.assistant.skill.AssistantSkillBudgetEnvelope;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRun;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillRunStep;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class SkillExecutionContext {
    private RightHandSkillRun run;
    private RightHandSkillRunStep step;
    private AssistantSkillBudgetEnvelope assistantBudgetEnvelope;
    private RightHandSkill skill;
    private List<MediaTextGenerateRequest.TextMessageItem> messages;
    private List<SkillInputPart> inputParts;
    private String responseMode;
    private String responseSchemaJson;
    private Long projectId;
    private Long episodeId;
    private String logicalCallKey;
    private String callIdentity;
    private String bizTaskType;
}

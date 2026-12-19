package cn.tolim.righthand.application.core.runtime.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("right_hand_runtime_agent_skill_ref")
public class RightHandRuntimeAgentSkillRef {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long agentVersionId;
    private Long skillId;
    private Long skillVersionId;
    private String skillCode;
    private String packageDigest;
}

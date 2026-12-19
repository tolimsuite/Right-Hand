package cn.tolim.righthand.application.core.skill.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "right_hand_skill_run_step", excludeProperty = "remark")
public class RightHandSkillRunStep extends BaseEntity implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long runId;
    private Integer stepSeq;
    private String stepKey;
    private String stepExecutionId;
    private Long skillId;
    private Long skillVersionId;
    private String actionMode;
    private Integer workflowAttempt;
    private String orchestrationStatus;
    private String checkpointJson;
    private String delFlag;
}

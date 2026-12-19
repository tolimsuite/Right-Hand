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
@TableName(value = "right_hand_skill_run_task_link", excludeProperty = "remark")
public class RightHandSkillRunTaskLink extends BaseEntity implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long runId;
    private Long stepId;
    private String stepExecutionId;
    private Integer workflowAttempt;
    private String logicalCallKey;
    private Long mediaTaskId;
    private String delFlag;
}

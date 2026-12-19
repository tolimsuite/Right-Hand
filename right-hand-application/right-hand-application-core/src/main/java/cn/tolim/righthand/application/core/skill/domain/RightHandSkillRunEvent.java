package cn.tolim.righthand.application.core.skill.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_skill_run_event")
public class RightHandSkillRunEvent implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long runId;
    private String eventKey;
    private String eventType;
    private String stage;
    private Long stepId;
    private Long mediaTaskId;
    private String payloadJson;
    private Date createTime;
}

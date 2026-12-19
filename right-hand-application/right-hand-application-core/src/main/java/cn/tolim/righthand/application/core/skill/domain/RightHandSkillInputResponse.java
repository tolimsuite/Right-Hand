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
@TableName(value = "right_hand_skill_input_response", excludeProperty = "remark")
public class RightHandSkillInputResponse extends BaseEntity implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long inputRequestId;
    private Long runId;
    private Long userId;
    private String responseKey;
    private String responseDigest;
    private String answersJson;
    private String delFlag;
}

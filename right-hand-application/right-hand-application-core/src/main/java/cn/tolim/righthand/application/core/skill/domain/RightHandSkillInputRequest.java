package cn.tolim.righthand.application.core.skill.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "right_hand_skill_input_request", excludeProperty = "remark")
public class RightHandSkillInputRequest extends BaseEntity implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long runId;
    private String requestKey;
    private Integer roundNo;
    private String status;
    private String schemaDigest;
    private String contextVersion;
    private String acceptedRevision;
    private String questionBundleJson;
    private Date expiresAt;
    private Date answeredAt;
    private String delFlag;
}

package cn.tolim.righthand.application.core.skill.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_skill_draft")
public class RightHandSkillDraft implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long skillId;
    private Long ownerUserId;
    private String activeKey;
    private Long creatorRunId;
    private Long creatorStepId;
    private String creatorRequestKey;
    private String provenanceJson;
    private String draftJson;
    private String draftDigest;
    private String status;
    private String createBy;
    private Date createTime;
    private String updateBy;
    private Date updateTime;
}

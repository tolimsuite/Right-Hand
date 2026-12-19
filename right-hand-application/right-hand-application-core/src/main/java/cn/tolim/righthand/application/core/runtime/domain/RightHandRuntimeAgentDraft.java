package cn.tolim.righthand.application.core.runtime.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_runtime_agent_draft")
public class RightHandRuntimeAgentDraft extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long agentId;
    private Long ownerUserId;
    private String activeKey;
    private Long baseVersionId;
    private String draftJson;
    private String draftDigest;
    private String status;
}

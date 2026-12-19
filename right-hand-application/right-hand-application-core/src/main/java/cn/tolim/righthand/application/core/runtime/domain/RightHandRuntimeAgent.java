package cn.tolim.righthand.application.core.runtime.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_runtime_agent")
public class RightHandRuntimeAgent extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String agentCode;
    private String agentFamily;
    private String name;
    private String description;
    private String iconUrl;
    private String ownerType;
    private Long ownerUserId;
    private String visibility;
    private Long currentVersionId;
    private String status;
    private String delFlag;
}

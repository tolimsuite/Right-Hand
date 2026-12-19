package cn.tolim.righthand.application.core.runtime.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_runtime_plan")
public class RightHandRuntimePlan extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long runId;
    private Long revision;
    private Long parentRevision;
    private Long agentVersionId;
    private String protocolVersion;
    private Integer plannerAttemptNo;
    private String definitionJson;
    private String inputContextDigest;
    private String definitionDigest;
    private String quoteDigest;
    private Long mediaTaskId;
    private String status;
    private String delFlag;
}

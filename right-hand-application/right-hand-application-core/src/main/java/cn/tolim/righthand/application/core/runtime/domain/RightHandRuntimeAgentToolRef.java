package cn.tolim.righthand.application.core.runtime.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("right_hand_runtime_agent_tool_ref")
public class RightHandRuntimeAgentToolRef {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long agentVersionId;
    private String toolCode;
    private String contractVersion;
    private String schemaDigest;
}

package cn.tolim.righthand.application.core.runtime.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_runtime_command")
public class RightHandRuntimeCommand extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long actorId;
    private Long sessionId;
    private String clientRequestId;
    private String payloadDigest;
    private String commandType;
    private String status;
    private String resultJson;
    private String errorCode;
    private String delFlag;
}

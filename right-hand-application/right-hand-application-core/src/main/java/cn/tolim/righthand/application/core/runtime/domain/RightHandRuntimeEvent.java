package cn.tolim.righthand.application.core.runtime.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_runtime_event")
public class RightHandRuntimeEvent {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long sessionId;
    private Long runId;
    private Long seq;
    private String eventType;
    private String entityId;
    private Long entityRevision;
    private String causationId;
    private String payloadJson;
    private Date publishedAt;
    private Integer publishAttempt;
    private Date nextRetryAt;
    private Date createTime;
}

package cn.tolim.righthand.application.core.generation.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_chat_message")
public class RightHandChatMessage extends BaseEntity implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long sessionId;
    private Long runId;
    private Long mediaTaskId;
    private Long seqNo;
    private String clientMessageId;
    private String requestHash;
    private String role;
    private String status;
    private String mediaType;
    private String modelCode;
    private String toolCallId;
    private String contentText;
    private String errorMessage;
    private Boolean contextAnchor;
    private String delFlag;
}

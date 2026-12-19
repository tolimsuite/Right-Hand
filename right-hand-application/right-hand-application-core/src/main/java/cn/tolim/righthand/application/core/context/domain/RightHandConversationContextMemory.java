package cn.tolim.righthand.application.core.context.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_conversation_context_memory")
public class RightHandConversationContextMemory {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String scopeType;
    private String scopeKey;
    private Long revision;
    private String sourceDigest;
    private String memoryJson;
    private Date createTime;
    private Date updateTime;
    private String delFlag;
}

package cn.tolim.righthand.application.core.generation.domain;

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
@TableName("right_hand_chat_session")
public class RightHandChatSession extends BaseEntity implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long userId;
    private Long skillId;
    private Long projectId;
    private Long episodeId;
    private Long workspaceId;
    private String nodeObjectId;
    private String sessionType;
    private String clientSessionId;
    private String title;
    private String baseInputJson;
    private Boolean reasoningEnabled;
    private String reasoningLevel;
    private Boolean showReasoning;
    private String contextSummary;
    private Long summaryUntilSeq;
    private Long contextAnchorMessageId;
    private Long lastMessageSeq;
    private Boolean favorite;
    private String status;
    private Date lastActiveTime;
    private String delFlag;
}

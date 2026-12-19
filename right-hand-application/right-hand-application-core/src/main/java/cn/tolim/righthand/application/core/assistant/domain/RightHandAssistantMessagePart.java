package cn.tolim.righthand.application.core.assistant.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_chat_message_part")
public class RightHandAssistantMessagePart extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long messageId;
    private Integer partSeq;
    private String partType;
    private String slotName;
    private String textContent;
    private Long resourceId;
    private String resourceRole;
    private String resourceUrl;
    private String thumbnailUrl;
    private String mimeType;
    private String metadataJson;
    private String contextScope;
    private String delFlag;
}

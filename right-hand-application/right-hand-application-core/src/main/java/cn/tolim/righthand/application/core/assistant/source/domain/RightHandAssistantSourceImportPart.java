package cn.tolim.righthand.application.core.assistant.source.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_assistant_source_import_part")
public class RightHandAssistantSourceImportPart extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long importId;
    private Integer partIndex;
    private String partKind;
    private String locatorJson;
    private Integer charStart;
    private Integer charEnd;
    private Integer charCount;
    private Integer wordCount;
    private String contentText;
    private String contentHash;
    private String status;
    private Integer attemptCount;
    private Long stateRevision;
    private String errorCode;
    private String errorDetail;
    private String leaseOwner;
    private Date leaseUntil;
    private Long fencingToken;
    private String delFlag;
}

package cn.tolim.righthand.application.core.skill.domain;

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
@TableName("right_hand_skill")
public class RightHandSkill extends BaseEntity implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String skillCode;
    private String name;
    private String description;
    private String capabilityDescription;
    private String iconUrl;
    private String ownerType;
    private Long ownerUserId;
    private String visibility;
    private Boolean cacheToDisk;
    private String coverDigest;
    private String coverMimeType;
    private Long coverUploadedBy;
    private Date coverVerifiedAt;
    private String moderationReason;
    private Long moderatedBy;
    private Date moderatedAt;
    private String invocationScope;
    private Long currentVersionId;
    private String executorType;
    private String modelCode;
    private String inputSchemaJson;
    private String outputSchemaJson;
    private String systemPrompt;
    private String reasoningPolicy;
    private Boolean defaultReasoningEnabled;
    private String defaultReasoningLevel;
    private Boolean showReasoningDefault;
    private Integer reasoningBudgetTokens;
    private Integer maxOutputTokens;
    private Integer contextWindowTokens;
    private Integer safetyMarginTokens;
    private String definitionJson;
    private String configHash;
    private String status;
    private String delFlag;
}

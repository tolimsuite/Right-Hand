package cn.tolim.righthand.application.core.skill.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_skill_version")
public class RightHandSkillVersion extends BaseEntity implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long skillId;
    private String versionCode;
    private String visibility;
    private String invocationScope;
    private String publishStatus;
    private String executorType;
    private String modelCode;
    private String modelConfigJson;
    private String packageDigest;
    private String manifestJson;
    private String inputSchemaJson;
    private String outputSchemaJson;
    private String systemPrompt;
    private String definitionJson;
    private Integer maxOutputTokens;
    private Integer contextWindowTokens;
    private Integer safetyMarginTokens;
    private String status;
    private String delFlag;
}

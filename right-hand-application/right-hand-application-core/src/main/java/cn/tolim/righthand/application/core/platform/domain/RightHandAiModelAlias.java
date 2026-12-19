package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_ai_model_alias")
public class RightHandAiModelAlias extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long legacyModelId;
    private String legacyModelCode;
    private Long modelId;
    private String capabilityCode;
    private String bindingCode;
}

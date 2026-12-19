package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_ai_business_model_binding")
public class RightHandAiBusinessModelBinding extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String funcCode;
    private Long modelId;
    private String capabilityCode;
    private Boolean defaultCapability;
    private String defaultsJson;
    private Integer sortOrder;
}

package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_ai_model_migration")
public class RightHandAiModelMigration extends BaseEntity {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String requestKey;
    private String requestDigest;
    private String status;
    private Integer affectedModels;

    @JsonIgnore
    private String beforeJson;

    @JsonIgnore
    private String afterJson;
}

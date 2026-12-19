package cn.tolim.righthand.application.core.skill.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "right_hand_skill_resource", excludeProperty = "remark")
public class RightHandSkillResource extends BaseEntity implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long skillVersionId;
    private String resourceKey;
    private String resourceType;
    private String objectKey;
    private String contentDigest;
    private String mimeType;
    private Long sizeBytes;
    private String routeJson;

    @TableField(select = false)
    private String contentText;

    private String status;
    private String delFlag;
}

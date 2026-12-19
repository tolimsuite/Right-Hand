package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_ai_model_func_config")
public class RightHandAiModelFuncConfig extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "功能名称")
    private String funcName;

    @Excel(name = "功能编码，唯一")
    private String funcCode;

    @Excel(name = "模型大类：text/image/video/audio")
    private String modelType;

    @Excel(name = "生成模式：如 image_edit/image_upscale/text_to_image")
    private String generateMode;

    @Excel(name = "可选模型ID列表JSON数组，如 [1,2,3]")
    private String modelIds;

    @TableField(exist = false)
    private java.util.List<RightHandAiBusinessModelBinding> modelBindings;

    @TableField(exist = false)
    private String removedModelReplacementCode;

    @Excel(name = "状态：0启用 1停用")
    private String status;

    private String delFlag;
}

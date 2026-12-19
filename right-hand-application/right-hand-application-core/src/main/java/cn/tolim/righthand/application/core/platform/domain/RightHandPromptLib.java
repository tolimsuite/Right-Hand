package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_prompt_lib")
public class RightHandPromptLib extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "所属用户ID (0表示官方预设，非0表示用户自定义私有)")
    private Long userId;

    @Excel(name = "提示词分类 (枚举如: style视频风格, camera镜头语言, subject主体描述等)")
    private String promptType;

    @Excel(name = "提示词名称 (用于前端UI下拉框/卡片展示，如: 赛博朋克风、希区柯克变焦)")
    private String promptName;

    @Excel(name = "提示词具体内容 (发给大模型的实际文本/咒语)")
    private String promptContent;

    @Excel(name = "提示词英文")
    private String promptContentEn;

    @Excel(name = "效果预览图URL (可选，用于前端展示该提示词的示例效果)")
    @MediaUrl
    private String coverUrl;

    @Excel(name = "展示排序 (数值越小越靠前，主要用于官方提示词排序)")
    private Long sortOrder;

    @Excel(name = "版本")
    private Integer version;

    @Excel(name = "状态 (0正常 1停用，用于官方下架某个提示词)")
    private String status;

    private String delFlag;
}

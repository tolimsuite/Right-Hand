package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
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
@TableName(value = "right_hand_ai_voice_tag")
public class RightHandAiVoiceTag extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "标签类型")
    private String tagType;

    @Excel(name = "标签编码")
    private String tagCode;

    @Excel(name = "标签展示名")
    private String tagName;

    @Excel(name = "排序")
    private Integer sortOrder;

    @Excel(name = "状态")
    private String status;

    private String delFlag;
}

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
@TableName(value = "right_hand_gen_agent_pool")
public class RightHandGenAgentPool extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "步骤")
    private String step;

    @Excel(name = "业务场景编码")
    private String bizCategoryCode;

    @Excel(name = "创作模式")
    private String creationMode;

    @Excel(name = "剧本类型")
    private String scriptType;

    @Excel(name = "模型策略")
    private String strategy;

    @Excel(name = "智能体编码")
    private String agentCode;

    @Excel(name = "默认模型")
    private String modelCode;

    @Excel(name = "默认清晰度")
    private String resolution;

    @Excel(name = "默认比例")
    private String aspectRatio;

    @Excel(name = "是否默认")
    private String isDefault;

    @Excel(name = "显示顺序")
    private Integer sortOrder;

    @Excel(name = "状态")
    private String status;

    private String delFlag;
}

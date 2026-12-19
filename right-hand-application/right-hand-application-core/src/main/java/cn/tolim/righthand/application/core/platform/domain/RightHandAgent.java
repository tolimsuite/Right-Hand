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
@TableName(value = "right_hand_agent")
public class RightHandAgent extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "智能体编码")
    private String agentCode;

    @Excel(name = "智能体名称")
    private String name;

    @Excel(name = "智能体图标")
    @MediaUrl
    private String iconUrl;

    @Excel(name = "副标题")
    private String subTitle;

    @Excel(name = "介绍")
    private String introduction;

    @Excel(name = "系统提示词正文")
    private String promptContent;

    @Excel(name = "默认模型编码")
    private String modelCode;

    @Excel(name = "业务分类编码")
    private String bizCategoryCode;

    @Excel(name = "状态", readConverterExp = "1=启用,0=停用")
    private Integer status;

    private String delFlag;
}

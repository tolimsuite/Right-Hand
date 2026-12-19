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
@TableName(value = "right_hand_config")
public class RightHandConfig extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "配置类型")
    private String category;

    @Excel(name = "配置名称")
    private String configName;

    @Excel(name = "配置值")
    private String configValue;

    @Excel(name = "说明")
    private String configDict;

    private String delFlag;

    @Excel(name = "显示顺序")
    private Integer orderNum;

    @Excel(name = "版本")
    private Long version;

    @Excel(name = "更新IP")
    private String updateIp;

    @Excel(name = "租户Id")
    private Long tenantId;
}

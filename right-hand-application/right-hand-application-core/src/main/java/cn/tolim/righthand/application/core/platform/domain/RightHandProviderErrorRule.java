package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_provider_error_rule")
public class RightHandProviderErrorRule extends BaseEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "厂商编码")
    private String providerCode;

    @Excel(name = "模型编码")
    private String modelCode;

    @Excel(name = "规则名称")
    private String ruleName;

    @Excel(name = "匹配类型")
    private String matchType;

    @Excel(name = "匹配内容")
    private String matchPattern;

    private String matchField;

    private Integer caseSensitive;

    @Excel(name = "错误码")
    private String errorCode;

    private String userMessage;

    private Integer priority;

    private Integer enabled;

    private Integer isBuiltin;
}

package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.math.BigDecimal;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_balance_log")
public class RightHandBalanceLog extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "变动类型 (consume消费/refund退款/freeze冻结/unfreeze解冻)")
    private String changeType;

    @Excel(name = "变动金额 (正数增加, 负数减少)")
    private BigDecimal amount;

    @Excel(name = "变动前余额")
    private BigDecimal beforeBalance;

    @Excel(name = "变动后余额")
    private BigDecimal afterBalance;

    @Excel(name = "关联业务ID (业务流水号等)")
    private String relatedId;

    @Excel(name = "业务类型 (chat对话/create创作/refund退款等)")
    private String bizType;

    @Excel(name = "业务名称 (对话消耗/创作消耗等)")
    private String bizName;

    private String modelCode;

    private String delFlag;
}

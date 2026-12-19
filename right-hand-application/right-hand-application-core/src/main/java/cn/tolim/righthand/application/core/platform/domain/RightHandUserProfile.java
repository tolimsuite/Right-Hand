package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_user_profile")
public class RightHandUserProfile extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "用户ID (关联sys_user.user_id)")
    private Long userId;

    @Excel(name = "账户余额 (元)")
    private BigDecimal balance;

    @Excel(name = "冻结余额 (元)")
    private BigDecimal frozenBalance;

    @Excel(name = "会员等级编码 (关联right_hand_member_level.level_code)")
    private String memberLevel;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @Excel(name = "会员到期时间 (NULL非会员)", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss")
    private Date memberExpireTime;

    @Excel(name = "累计消费金额")
    private BigDecimal totalConsumption;

    private Integer wechatNotifyEnabled;

    private Integer balanceReminderAvailable;

    private Integer publishEnabled;

    private String delFlag;
}

package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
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
@TableName(value = "right_hand_storyboard_batch")
public class RightHandStoryboardBatch extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "父任务ID")
    private Long parentTaskId;

    @Excel(name = "场景ID")
    private Long sceneId;

    @Excel(name = "批次序号")
    private Integer batchIndex;

    @Excel(name = "场次序号清单JSON")
    private String shotCodes;

    @Excel(name = "批次状态")
    private String status;

    @Excel(name = "计费状态")
    private String billingStatus;

    @Excel(name = "预冻结金额")
    private BigDecimal frozenAmount;

    @Excel(name = "结算金额")
    private BigDecimal settledAmount;

    @Excel(name = "重试轮次")
    private Integer retryRound;

    @TableField(value = "result_data")
    private String resultData;

    @Excel(name = "产出分镜数")
    private Integer shotCount;

    @Excel(name = "失败原因")
    private String errorMessage;

    @Excel(name = "镜头组计划ID")
    @TableField(value = "shot_group_plan_id")
    private Long shotGroupPlanId;

    private String delFlag;
}

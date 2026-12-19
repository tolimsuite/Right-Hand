package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_extract_task")
public class RightHandExtractTask extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "项目ID")
    private Long projectId;

    @Excel(name = "剧集ID(电影为0)")
    private Long episodeId;

    @Excel(name = "用户ID")
    private Long userId;

    @Excel(name = "任务类型")
    private String taskType;

    @Excel(name = "状态: PENDING/PROCESSING/SUCCEEDED/FAILED/CANCELLED")
    private String status;

    @Excel(name = "输入快照JSON")
    private String inputSnapshot;

    @Excel(name = "结果数据JSON")
    private String resultData;

    @Excel(name = "错误信息")
    private String errorMessage;

    @JsonIgnore
    private String errorDetailJson;

    @Excel(name = "提取资产总数")
    private Integer totalCount;

    private String delFlag;

    @Excel(name = "AI模型编码")
    private String modelCode;

    private String billingStatus;

    private java.math.BigDecimal frozenAmount;

    private String billingTraceId;

    private String billingSnapshotJson;

    private java.math.BigDecimal actualCost;
}

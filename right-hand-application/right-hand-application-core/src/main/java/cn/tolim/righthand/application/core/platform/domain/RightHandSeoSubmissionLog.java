package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_seo_submission_log")
public class RightHandSeoSubmissionLog extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String batchNo;
    private Long pageId;
    private String provider;
    private String channel;
    private String triggerType;
    private String submitStatus;
    private String urlSnapshot;
    private Integer httpStatus;
    private String responseSummary;
    private String errorCode;
    private String errorMessage;
    private Long operatorId;
    private String operatorName;
    private String delFlag;
}

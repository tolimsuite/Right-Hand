package cn.tolim.righthand.application.core.platform.domain.media;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_media_task_anomaly_audit")
public class RightHandMediaTaskAnomalyAudit extends BaseEntity {
    @Serial
    private static final long serialVersionUID = 1L;

    @TableId
    private Long id;

    private Long anomalyId;
    private Long taskId;
    private String action;
    private Long operatorId;
    private String operatorName;
    private String reason;
    private String beforeStatus;
    private String afterStatus;
    private String detailJson;
}

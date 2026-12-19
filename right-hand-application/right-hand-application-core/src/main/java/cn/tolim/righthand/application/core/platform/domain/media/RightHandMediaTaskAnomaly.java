package cn.tolim.righthand.application.core.platform.domain.media;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.util.Date;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_media_task_anomaly")
public class RightHandMediaTaskAnomaly extends BaseEntity {
    @Serial
    private static final long serialVersionUID = 1L;

    @TableId
    private Long id;

    private Long taskId;
    private String status;
    private String anomalyType;
    private Integer failureCount;
    private String lastProviderStatus;
    private String lastErrorMessage;
    private Date firstDetectedTime;
    private Date lastDetectedTime;
    private Date lastRecheckTime;
    private Date nextRecheckTime;
    private String waitReason;
    private String resolutionType;
    private Date resolvedTime;
}

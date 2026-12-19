package cn.tolim.righthand.application.core.platform.domain.media;

import cn.tolim.righthand.communal.core.domain.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("right_hand_media_task_anomaly_config")
public class RightHandMediaTaskAnomalyConfig extends BaseEntity {
    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.INPUT)
    private Long id;

    private Boolean enabled;
    private Integer anomalyThresholdSeconds;
    private Integer autoRecheckIntervalSeconds;
    private Integer adminRefreshSeconds;
}

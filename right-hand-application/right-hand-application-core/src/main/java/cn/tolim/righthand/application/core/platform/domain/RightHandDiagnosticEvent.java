package cn.tolim.righthand.application.core.platform.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_diagnostic_event")
public class RightHandDiagnosticEvent {
    @TableId
    private String eventId;

    private String requestId;
    private String correlationKey;
    private String requestTime;
    private Long userId;
    private String source;
    private String diagnosticJson;
    private String reportId;
    private Date createTime;
    private String createBy;
}

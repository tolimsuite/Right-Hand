package cn.tolim.righthand.application.core.platform.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_diagnostic_trace")
public class RightHandDiagnosticTrace {
    @TableId
    private String taskKey;

    private String requestId;
    private String requestJson;
    private Date createTime;
    private String createBy;
}

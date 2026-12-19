package cn.tolim.righthand.application.core.platform.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_diagnostic_delivery")
public class RightHandDiagnosticDelivery {
    @TableId
    private String reportId;

    private String eventId;
    private String protectedOptions;
    private String envelopeJson;
    private String protectedReceipt;
    private String status;
    private String resultMessage;
    private Date createTime;
    private String createBy;
    private Date updateTime;
    private String updateBy;
}

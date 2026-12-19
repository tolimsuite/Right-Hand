package cn.tolim.righthand.application.core.billing.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;

@Data
public class CreditConsumeRecordVO implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private String bizTraceId;

    private String bizType;

    private String bizTypeName;

    private String bizName;

    private String modelName;

    private BigDecimal changeAmount;

    private BigDecimal consumedAmount;

    private BigDecimal frozenAmount;

    private Boolean hasRefund;

    private BigDecimal refundAmount;

    private BigDecimal extraAmount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}

package cn.tolim.righthand.application.core.platform.domain.dto;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;

@Data
public class BalanceConsumeAggDTO implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private String relatedId;

    private Long lastId;

    private Date createTime;

    private BigDecimal changeAmount;

    private BigDecimal frozenAmount;

    private BigDecimal refundAmount;

    private BigDecimal extraAmount;

    private String bizType;

    private String bizName;

    private String modelCode;
}

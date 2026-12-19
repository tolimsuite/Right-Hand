package cn.tolim.righthand.application.core.platform.domain.dto;

import java.math.BigDecimal;
import lombok.Data;

@Data
public class BalanceAdjustDto {
    private Long userId;

    private BigDecimal amount;

    private String adjustType;

    private String reason;
}

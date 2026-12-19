package cn.tolim.righthand.application.core.billing.vo;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import lombok.Data;

@Data
public class InputPricingVO implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private Boolean imageSupported;

    private BigDecimal imageUnitPrice;

    private Integer imageFreeCount;

    private Integer imageMaxCount;

    private Boolean videoSupported;

    private BigDecimal videoUnitPrice;

    private Integer videoMaxSeconds;

    private Integer videoMaxCount;
}

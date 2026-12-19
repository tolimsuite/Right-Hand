package cn.tolim.righthand.application.core.runtime.tool;

import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;

@Data
public class RuntimeToolBillingIntent {
    private String mediaType;
    private String normalizedRequestJson;
    private String requestDigest;
    private String quoteId;
    private String quoteDigest;
    private Date quoteExpiresAt;
    private BigDecimal quotedUpperBound;
}

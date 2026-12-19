package cn.tolim.righthand.application.core.billing.vo;

import java.io.Serial;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BillingColumnVO implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private String key;

    private String label;

    private String unit;

    private String type;
}

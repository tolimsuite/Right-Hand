package cn.tolim.righthand.application.core.billing.dto;

import java.io.Serial;
import java.io.Serializable;
import lombok.Data;

@Data
public class BillingDetailRequest implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private String modelType;

    private String modelName;
}

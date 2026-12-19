package cn.tolim.righthand.application.core.billing.model;

import java.util.List;
import lombok.Data;

@Data
public class BillingParamDef {

    private String code;

    private String name;

    private String type;

    private boolean required;

    private String unit;

    private List<String> options;
}

package cn.tolim.righthand.application.core.billing.dto;

import com.alibaba.fastjson2.annotation.JSONField;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.Map;
import lombok.Data;

@Data
public class BillingInput {

    private String mediaType;

    private Map<String, Object> params;

    private boolean inputMetadataPending;

    @JsonIgnore
    @JSONField(serialize = false, deserialize = false)
    private transient BillingBudgetContext budgetContext;

    public BillingInput() {}

    public BillingInput(String mediaType, Map<String, Object> params) {
        this.mediaType = mediaType;
        this.params = params;
    }
}

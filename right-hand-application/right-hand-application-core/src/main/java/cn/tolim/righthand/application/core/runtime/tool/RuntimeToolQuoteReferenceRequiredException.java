package cn.tolim.righthand.application.core.runtime.tool;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;

public final class RuntimeToolQuoteReferenceRequiredException extends RuntimeException {
    private final String evidenceJson;

    public RuntimeToolQuoteReferenceRequiredException(JSONObject evidence) {
        super("OPERATION_QUOTE_REFERENCE_REVALIDATION_REQUIRED");
        evidenceJson = JSON.toJSONString(evidence);
    }

    public JSONObject evidence() {
        return JSON.parseObject(evidenceJson);
    }
}

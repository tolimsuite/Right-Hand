package cn.tolim.righthand.application.core.agent;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Data;

@Data
public class AgentModelDefault {
    private String modelCode;

    private Map<String, Object> defaultParams = new LinkedHashMap<>();

    public AgentModelDefault() {}

    public AgentModelDefault(String modelCode) {
        this.modelCode = modelCode;
    }

    public AgentModelDefault(String modelCode, Map<String, Object> defaultParams) {
        this.modelCode = modelCode;
        if (defaultParams != null) {
            this.defaultParams = new LinkedHashMap<>(defaultParams);
        }
    }

    public boolean hasDefaultParams() {
        return defaultParams != null && !defaultParams.isEmpty();
    }
}

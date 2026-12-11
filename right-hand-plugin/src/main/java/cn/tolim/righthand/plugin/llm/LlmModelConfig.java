package cn.tolim.righthand.plugin.llm;

import cn.tolim.righthand.communal.validation.Validate;

public record LlmModelConfig(String channelName, String modelId, String baseUrl, String apiKeyCiphertext) {

    public LlmModelConfig {
        Validate.notBlank(channelName, "channelName");
        Validate.notBlank(modelId, "modelId");
    }
}

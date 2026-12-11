package cn.tolim.righthand.plugin.llm;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

public record LlmChatResult(String text, int inputTokens, int outputTokens) {

    public LlmChatResult {
        Validate.notNull(text, "text");
        Validate.isTrue(inputTokens >= 0, CommunalErrorCode.INVALID_ARGUMENT, "inputTokens");
        Validate.isTrue(outputTokens >= 0, CommunalErrorCode.INVALID_ARGUMENT, "outputTokens");
    }
}

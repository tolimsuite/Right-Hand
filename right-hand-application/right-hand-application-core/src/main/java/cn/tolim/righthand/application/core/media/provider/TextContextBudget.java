package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.provider.impl.MinimaxH3ContextIrClient;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;

public final class TextContextBudget {
    private TextContextBudget() {}

    public record Limits(int context, int input, int output, int utilizationPercent, boolean requiresTokenWindow) {
        public long usableContext() {
            return (long) context * utilizationPercent / 100;
        }
    }

    public static Limits limits(AiModelConfigVo model) {
        JSONObject cap;
        try {
            cap = model == null || model.getCapabilityJson() == null
                    ? new JSONObject()
                    : JSON.parseObject(model.getCapabilityJson());
        } catch (RuntimeException invalid) {
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                    Messages.get("error.application_core.media.provider.text_context_budget.1"));
        }
        if (cap == null) cap = new JSONObject();
        int percent = number(cap, "contextUtilizationPercent");
        if (percent == 0) percent = 90;
        if (percent < 1 || percent > 90)
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                    Messages.get("error.application_core.media.provider.text_context_budget.2"));
        boolean requiresTokenWindow = model == null || !MinimaxH3ContextIrClient.PROTOCOL.equals(model.getProtocol());
        return new Limits(
                smaller(number(cap, "contextWindowTokens"), number(cap, "channelContextWindowTokens")),
                smaller(number(cap, "maxInputTokens"), number(cap, "channelMaxInputTokens")),
                smaller(number(cap, "maxOutputTokens"), number(cap, "channelMaxOutputTokens")),
                percent,
                requiresTokenWindow);
    }

    public static void validate(int input, int conservativeBytes, int output, Limits limits) {
        if (limits.context() == 0 && limits.requiresTokenWindow())
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                    Messages.get("error.application_core.media.provider.text_context_budget.3"));
        boolean tooLarge = input > TextOutputLimitResolver.ABSOLUTE_INPUT_TOKENS
                || conservativeBytes > 16 * 1024 * 1024
                || limits.input() > 0 && input > limits.input()
                || limits.context() > 0 && (long) input + output > limits.usableContext();
        if (!tooLarge) return;
        throw TaskErrorPresentation.fromCode(
                        TaskErrorCode.USER_INPUT_TOO_LONG,
                        Messages.get("error.application_core.media.provider.text_context_budget.4"))
                .setDetailMessage(JSONObject.of(
                                "reason",
                                "TEXT_CONTEXT_BUDGET_EXCEEDED",
                                "estimatedInputTokens",
                                input,
                                "reservedOutputTokens",
                                output,
                                "contextWindowTokens",
                                limits.context(),
                                "maxInputTokens",
                                limits.input(),
                                "usableContextTokens",
                                limits.usableContext(),
                                "utilizationPercent",
                                limits.utilizationPercent())
                        .toJSONString());
    }

    private static int number(JSONObject cap, String key) {
        if (!cap.containsKey(key)) return 0;
        Object value = cap.get(key);
        if (value == null || value instanceof Number number && number.doubleValue() == 0D) return 0;
        if (!(value instanceof Number number)
                || number.longValue() < 1
                || number.longValue() > Integer.MAX_VALUE
                || number.doubleValue() != number.longValue())
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                    Messages.get("error.application_core.media.provider.text_context_budget.1"));
        return number.intValue();
    }

    private static int smaller(int left, int right) {
        return left == 0 ? right : right == 0 ? left : Math.min(left, right);
    }
}

package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.LinkedHashMap;
import java.util.Map;

public final class TextGenerationControl {

    private TextGenerationControl() {}

    public static void normalize(MediaTextGenerateRequest request, boolean streamingEntry) {
        if (request == null) {
            return;
        }
        Map<String, Object> options =
                request.getOptions() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(request.getOptions());
        if (request.getReasoningEnabled() == null) {
            request.setReasoningEnabled(booleanValue(options.remove(TextReasoningOptionsResolver.ENABLED_KEY)));
        } else {
            options.remove(TextReasoningOptionsResolver.ENABLED_KEY);
        }
        if (request.getReasoningLevel() == null) {
            request.setReasoningLevel(stringValue(options.remove(TextReasoningOptionsResolver.LEVEL_KEY)));
        } else {
            options.remove(TextReasoningOptionsResolver.LEVEL_KEY);
        }
        if (request.getReasoningBudgetTokens() == null) {
            request.setReasoningBudgetTokens(integerValue(options.remove(TextReasoningOptionsResolver.BUDGET_KEY)));
        } else {
            options.remove(TextReasoningOptionsResolver.BUDGET_KEY);
        }
        if (request.getIncludeReasoning() == null) {
            request.setIncludeReasoning(booleanValue(options.remove(TextReasoningOptionsResolver.INCLUDE_KEY)));
        } else {
            options.remove(TextReasoningOptionsResolver.INCLUDE_KEY);
        }
        request.setReasoningEnabled(Boolean.TRUE.equals(request.getReasoningEnabled()));
        request.setIncludeReasoning(Boolean.TRUE.equals(request.getIncludeReasoning())
                && Boolean.TRUE.equals(request.getReasoningEnabled()));
        Integer reasoningBudgetTokens = request.getReasoningBudgetTokens();
        if (reasoningBudgetTokens != null && reasoningBudgetTokens < 0) {
            throw new ServiceException(Messages.get("error.application_core.media.provider.text_generation_control.1"));
        }
        if (Integer.valueOf(0).equals(reasoningBudgetTokens)) {
            request.setReasoningBudgetTokens(null);
        }
        if (streamingEntry) {
            if (Boolean.FALSE.equals(request.getStream())) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.text_generation_control.2"));
            }
            request.setStream(Boolean.TRUE);
        } else if (request.getStream() == null) {
            request.setStream(
                    request.getPreferNonStream() != null && !Boolean.TRUE.equals(request.getPreferNonStream()));
        }
        request.setOptions(options.isEmpty() ? null : options);
    }

    public static boolean isStreaming(MediaTextGenerateRequest request) {
        return request != null && Boolean.TRUE.equals(request.getStream());
    }

    private static Boolean booleanValue(Object value) {
        return value == null ? null : Boolean.parseBoolean(String.valueOf(value));
    }

    private static String stringValue(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private static Integer integerValue(Object value) {
        if (value == null) {
            return null;
        }
        try {
            long parsed = value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
            return parsed > Integer.MAX_VALUE
                    ? Integer.MAX_VALUE
                    : parsed < Integer.MIN_VALUE ? Integer.MIN_VALUE : (int) parsed;
        } catch (Exception ignored) {
            throw new ServiceException(Messages.get("error.application_core.media.provider.text_generation_control.1"));
        }
    }
}

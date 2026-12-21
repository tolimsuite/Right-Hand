package cn.tolim.righthand.application.core.tokendance.provider.text;

import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class TokenDanceKimiOptions {
    private TokenDanceKimiOptions() {}

    static void apply(String model, MediaTextGenerateRequest request, Map<String, Object> options) {
        if (!Set.of("kimi-k2.5", "kimi-k2.6", "kimi-k2.7-code", "kimi-k3").contains(model)) return;
        boolean alwaysThinking = Set.of("kimi-k2.7-code", "kimi-k3").contains(model);
        boolean enabled = alwaysThinking || Boolean.TRUE.equals(request.getReasoningEnabled());
        options.remove("thinking");
        options.remove("reasoning_effort");
        if ("kimi-k3".equals(model)) {
            String level = request.getReasoningLevel();
            if (level == null || level.isBlank()) level = "max";
            if (!Set.of("low", "high", "max").contains(level))
                throw new ServiceException(
                        Messages.get("error.application_core.tokendance.provider.text.token_dance_kimi_options.1"));
            options.put("reasoning_effort", level);
        } else if (!alwaysThinking) {
            options.put("thinking", Map.of("type", enabled ? "enabled" : "disabled"));
        }
        if (!"kimi-k3".equals(model) && "required".equals(options.get("tool_choice"))) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.text.token_dance_kimi_options.2"));
        }
        Map<String, Object> requested = request.getOptions() == null ? Map.of() : request.getOptions();
        for (String key : List.of("temperature", "top_p", "presence_penalty", "frequency_penalty")) {
            if (requested.get(key) != null) {
                BigDecimal expected = switch (key) {
                    case "temperature" -> new BigDecimal(enabled ? "1" : "0.6");
                    case "top_p" -> new BigDecimal("0.95");
                    default -> BigDecimal.ZERO;
                };
                try {
                    if (new BigDecimal(String.valueOf(requested.get(key))).compareTo(expected) != 0) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.tokendance.provider.text.token_dance_kimi_options.3"));
                    }
                } catch (NumberFormatException ex) {
                    throw new ServiceException(
                            Messages.get("error.application_core.tokendance.provider.text.token_dance_kimi_options.4"));
                }
            }
            options.remove(key);
        }
    }
}

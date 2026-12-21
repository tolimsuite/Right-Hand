package cn.tolim.righthand.application.core.media.provider.impl;

import cn.tolim.righthand.application.core.media.constants.MediaInternalOptionKeys;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
final class DeepSeekRequestOptions {
    private DeepSeekRequestOptions() {}

    static boolean internal(String key) {
        return key != null
                && (key.startsWith("_right_hand_")
                        || MediaInternalOptionKeys.isInternal(key)
                        || Set.of("thinking_level", "thinkingConfig").contains(key));
    }

    static void validate(Map<String, Object> options, Set<String> fields) {
        if (options == null) return;
        for (String key : options.keySet())
            if (!internal(key) && !fields.contains(key))
                fail(Messages.get("error.application_core.media.provider.impl.deep_seek_request_options.1"));
        range(options, "temperature", 0, 2, false);
        range(options, "top_p", 0, 1, false);
        if (options.get("top_p") instanceof Number n && n.doubleValue() == 0)
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_request_options.2"));
        for (String key : Set.of("max_tokens", "max_completion_tokens", "maxOutputTokens"))
            range(options, key, 1, 393216, true);
        range(options, "top_logprobs", 0, 20, true);
        if (fields.contains("top_logprobs")
                && options.get("logprobs") != null
                && !(options.get("logprobs") instanceof Boolean))
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_request_options.3"));
        if (options.get("top_logprobs") != null && !Boolean.TRUE.equals(options.get("logprobs")))
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_request_options.4"));
        Object stop = options.get("stop");
        if (stop != null
                && !(stop instanceof String)
                && (!(stop instanceof Collection<?> values)
                        || values.size() > 16
                        || values.stream().anyMatch(value -> !(value instanceof String))))
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_request_options.5"));
        Object user = options.get("user_id");
        if (user != null && (!(user instanceof String value) || !value.matches("[a-zA-Z0-9_-]{1,512}")))
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_request_options.6"));
    }

    static void range(Map<String, Object> options, String key, double min, double max, boolean integer) {
        Object value = options.get(key);
        if (value == null) return;
        if (!(value instanceof Number n))
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_request_options.7"));
        double number = ((Number) value).doubleValue();
        if (!Double.isFinite(number) || number < min || number > max || integer && number != Math.floor(number))
            fail(Messages.get("error.application_core.media.provider.impl.deep_seek_request_options.8"));
    }

    static void fail(String message) {
        log.info(Messages.get("log.application_core.media.provider.impl.deep_seek_request_options.1", message));
        throw new ServiceException(message);
    }
}

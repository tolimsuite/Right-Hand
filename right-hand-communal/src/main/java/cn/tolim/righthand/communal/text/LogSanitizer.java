package cn.tolim.righthand.communal.text;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.regex.Pattern;

public final class LogSanitizer {

    private static final Pattern BEARER_TOKEN = Pattern.compile("(?i)bearer\\s+[A-Za-z0-9._~+/=-]{8,}");
    private static final Pattern API_KEY_TOKEN = Pattern.compile("sk-[A-Za-z0-9_-]{8,}");
    private static final Pattern NAMED_SECRET =
            Pattern.compile("(?i)(api[_-]?key|secret|token)\\s*[=:]\\s*([A-Za-z0-9._~+/=-]{4,})");

    private LogSanitizer() {
    }

    public static String sanitize(String message) {
        String result = BEARER_TOKEN.matcher(Validate.notNull(message, "message")).replaceAll("Bearer ***");
        result = API_KEY_TOKEN.matcher(result).replaceAll("sk-***");
        return NAMED_SECRET.matcher(result).replaceAll("$1=***");
    }
}

package cn.tolim.righthand.support.util;

import cn.tolim.righthand.support.i18n.Messages;
import java.util.Locale;

public final class UserFacingErrorMessage {
    private static final String INTEGER_TIMESTAMP_KEY = "error.support.user_facing.integer_timestamp";
    private static final String DEFAULT_MESSAGE_KEY = "error.support.user_facing.default";
    public static final String INTEGER_TIMESTAMP_ONLY = Messages.get(Locale.SIMPLIFIED_CHINESE, INTEGER_TIMESTAMP_KEY);
    private static final String LEGACY_TIMESTAMP_ERROR = "timestamp instructions must use integer seconds";

    private UserFacingErrorMessage() {}

    public static boolean isIntegerTimestampError(String message) {
        if (message == null) return false;
        String text = message.strip();
        return INTEGER_TIMESTAMP_ONLY.equals(text)
                || LEGACY_TIMESTAMP_ERROR.equalsIgnoreCase(text)
                || Messages.get(Locale.ENGLISH, INTEGER_TIMESTAMP_KEY).equalsIgnoreCase(text);
    }

    public static String localize(String message, String fallback) {
        if (isIntegerTimestampError(message)) return Messages.get(INTEGER_TIMESTAMP_KEY);
        if (containsChinese(message)) return message;
        return containsChinese(fallback) ? fallback : Messages.get(DEFAULT_MESSAGE_KEY);
    }

    private static boolean containsChinese(String text) {
        return text != null
                && text.codePoints().anyMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN);
    }
}

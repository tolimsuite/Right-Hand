package cn.tolim.righthand.communal.i18n;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Objects;
import java.util.ResourceBundle;

public final class Messages {

    private static final String DEFAULT_BASE_NAME = "i18n.messages";

    private Messages() {
    }

    public static String get(Locale locale, String key, Object... arguments) {
        return getFrom(locale, DEFAULT_BASE_NAME, key, arguments);
    }

    public static String getFrom(Locale locale, String baseName, String key, Object... arguments) {
        Objects.requireNonNull(locale, "locale");
        Objects.requireNonNull(baseName, "baseName");
        Objects.requireNonNull(key, "key");
        String pattern = find(baseName, locale, key);
        if (pattern == null && !DEFAULT_BASE_NAME.equals(baseName)) {
            pattern = find(DEFAULT_BASE_NAME, locale, key);
        }
        if (pattern == null) {
            pattern = key;
        }
        if (arguments == null || arguments.length == 0) {
            return pattern;
        }
        return MessageFormat.format(pattern, arguments);
    }

    private static String find(String baseName, Locale locale, String key) {
        try {
            ResourceBundle bundle = ResourceBundle.getBundle(baseName, locale);
            return bundle.containsKey(key) ? bundle.getString(key) : null;
        } catch (MissingResourceException absent) {
            return null;
        }
    }
}

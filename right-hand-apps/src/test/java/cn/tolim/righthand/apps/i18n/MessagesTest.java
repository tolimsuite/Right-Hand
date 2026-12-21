package cn.tolim.righthand.apps.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import cn.tolim.righthand.support.i18n.Messages;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

class MessagesTest {
    private static final ResourceBundle.Control CONTROL =
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[^{}]+\\}");

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void bundlesShareTheSameKeysAndPlaceholders() {
        ResourceBundle zh = bundle(Locale.SIMPLIFIED_CHINESE);
        ResourceBundle en = bundle(Locale.ENGLISH);

        assertEquals(zh.keySet(), en.keySet());
        for (String key : zh.keySet()) {
            assertEquals(placeholders(zh.getString(key)), placeholders(en.getString(key)), key);
        }
    }

    @Test
    void resolvesLocalizedMessagesWithArguments() {
        assertEquals("操作成功", Messages.get(Locale.SIMPLIFIED_CHINESE, "operation.success"));
        assertEquals("Operation successful", Messages.get(Locale.ENGLISH, "operation.success"));
        assertEquals(
                "The uploaded file name can be up to 120 characters",
                Messages.get(Locale.ENGLISH, "upload.filename.exceed.length", 120));
    }

    @Test
    void fallsBackToChineseForUnsupportedLocales() {
        assertEquals("操作成功", Messages.get(Locale.FRENCH, "operation.success"));
    }

    @Test
    void returnsTheKeyWhenMissing() {
        assertEquals("missing.message.key", Messages.get(Locale.ENGLISH, "missing.message.key"));
    }

    @Test
    void resolvesTheLocaleFromTheRequestContext() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        assertEquals("Operation successful", Messages.get("operation.success"));

        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        assertEquals("操作成功", Messages.get("operation.success"));
    }

    @Test
    void englishBundleContainsNoChinese() {
        ResourceBundle en = bundle(Locale.ENGLISH);
        boolean hasChinese = en.keySet().stream()
                .map(en::getString)
                .anyMatch(value -> value.codePoints()
                        .anyMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN));
        assertFalse(hasChinese);
    }

    private static ResourceBundle bundle(Locale locale) {
        return ResourceBundle.getBundle(Messages.BASE_NAME, locale, Messages.class.getClassLoader(), CONTROL);
    }

    private static String placeholders(String value) {
        Matcher matcher = PLACEHOLDER.matcher(value);
        List<String> result = new ArrayList<>();
        while (matcher.find()) {
            result.add(matcher.group());
        }
        Collections.sort(result);
        return result.toString();
    }
}

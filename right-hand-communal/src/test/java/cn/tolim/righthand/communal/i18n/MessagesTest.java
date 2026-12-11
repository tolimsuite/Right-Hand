package cn.tolim.righthand.communal.i18n;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessagesTest {

    private static final List<Locale> SUPPORTED_LOCALES =
            List.of(Locale.SIMPLIFIED_CHINESE, Locale.ENGLISH);

    @Test
    void everyErrorCodeAndEnumLabelIsTranslated() {
        for (Locale locale : SUPPORTED_LOCALES) {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.messages", locale);
            for (CommunalErrorCode errorCode : CommunalErrorCode.values()) {
                assertTrue(bundle.containsKey(errorCode.messageKey()),
                        "missing " + errorCode.messageKey() + " for " + locale);
            }
            for (TaskStatus status : TaskStatus.values()) {
                assertTrue(bundle.containsKey("enum.task_status." + status.code() + ".label"),
                        "missing task status label for " + status + " / " + locale);
            }
            for (ChannelCapability capability : ChannelCapability.values()) {
                assertTrue(bundle.containsKey("enum.channel_capability." + capability.code() + ".label"),
                        "missing capability label for " + capability + " / " + locale);
            }
        }
    }

    @Test
    void formatsArgumentsPerLocale() {
        assertEquals("排序字段不允许：name",
                Messages.get(Locale.SIMPLIFIED_CHINESE, "communal.sort_field_not_allowed", "name"));
        assertEquals("Sort field not allowed: name",
                Messages.get(Locale.ENGLISH, "communal.sort_field_not_allowed", "name"));
    }

    @Test
    void fallsBackToTheKeyWhenMissing() {
        assertEquals("missing.key", Messages.get(Locale.ENGLISH, "missing.key"));
    }

    @Test
    void unsupportedLocalesFallBackToTheDefaultBundle() {
        assertEquals("参数不合法", Messages.get(Locale.FRENCH, "communal.invalid_argument"));
    }

    @Test
    void domainBundlesFallBackToTheDefaultBundleThenTheKey() {
        assertEquals("参数不合法",
                Messages.getFrom(Locale.SIMPLIFIED_CHINESE, "i18n.unknown.messages", "communal.invalid_argument"));
        assertEquals("missing.key",
                Messages.getFrom(Locale.ENGLISH, "i18n.unknown.messages", "missing.key"));
    }
}

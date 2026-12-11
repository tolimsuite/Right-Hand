package cn.tolim.righthand.plugin;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorMessageResolver;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginErrorCodeTest {

    @Test
    void codesAreValidAndUniqueWithinThePluginDomain() {
        Set<String> codes = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        for (PluginErrorCode errorCode : PluginErrorCode.values()) {
            ErrorCode.validate(errorCode);
            assertTrue(codes.add(errorCode.code()), "duplicate code: " + errorCode.code());
            assertTrue(numbers.add(errorCode.number()), "duplicate number: " + errorCode.number());
            assertTrue(errorCode.code().matches("PLUGIN_\\d{4}"));
        }
    }

    @Test
    void messagesResolveFromThePluginBundlePerLocale() {
        for (Locale locale : List.of(Locale.SIMPLIFIED_CHINESE, Locale.ENGLISH)) {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.plugin.messages", locale);
            for (PluginErrorCode errorCode : PluginErrorCode.values()) {
                assertTrue(bundle.containsKey(errorCode.messageKey()),
                        "missing " + errorCode.messageKey() + " for " + locale);
            }
        }
        assertEquals("无可用渠道网关：video",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE, PluginErrorCode.NO_GATEWAY, "video"));
        assertEquals("No channel gateway available: video",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH, PluginErrorCode.NO_GATEWAY, "video"));
        assertEquals(502, PluginErrorCode.PROVIDER_FAILED.httpStatus().code());
    }
}

package cn.tolim.righthand.mgt.config.test.tester;

import cn.hutool.core.util.StrUtil;
import java.util.Map;
import java.util.Objects;

final class TesterPayloads {

    private TesterPayloads() {}

    static String str(Map<String, Object> payload, String key) {
        if (payload == null) {
            return "";
        }
        Object value = payload.get(key);
        if (Objects.isNull(value)) {
            return "";
        }
        return StrUtil.trimToEmpty(String.valueOf(value));
    }

    static String str(Map<String, Object> payload, String key, String defaultValue) {
        String value = str(payload, key);
        return StrUtil.isBlank(value) ? defaultValue : value;
    }

    static boolean bool(Map<String, Object> payload, String key, boolean defaultValue) {
        String value = str(payload, key);
        if (StrUtil.isBlank(value)) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value);
    }

    static int integer(Map<String, Object> payload, String key, int defaultValue) {
        String value = str(payload, key);
        if (StrUtil.isBlank(value)) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}

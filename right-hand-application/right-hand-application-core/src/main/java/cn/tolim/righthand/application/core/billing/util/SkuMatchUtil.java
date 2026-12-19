package cn.tolim.righthand.application.core.billing.util;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

public final class SkuMatchUtil {

    private SkuMatchUtil() {}

    public static boolean isMatch(Map<String, Object> matchConditions, Map<String, Object> actualParams) {
        if (matchConditions == null || matchConditions.isEmpty()) {
            return true;
        }
        if (actualParams == null) return false;
        for (Map.Entry<String, Object> entry : matchConditions.entrySet()) {
            String key = entry.getKey();
            Object matchValue = entry.getValue();

            if (key.endsWith("Min")) {
                String baseKey = key.substring(0, key.length() - 3);
                String maxKey = baseKey + "Max";
                Object maxVal = matchConditions.get(maxKey);
                if (!checkRange(actualParams.get(baseKey), matchValue, maxVal)) {
                    return false;
                }
                continue;
            }
            if (key.endsWith("Max")) {
                String minKey = key.substring(0, key.length() - 3) + "Min";
                if (matchConditions.containsKey(minKey)) {
                    continue;
                }
                if (!checkRange(actualParams.get(key.substring(0, key.length() - 3)), null, matchValue)) {
                    return false;
                }
                continue;
            }

            Object actualValue = actualParams.get(key);
            if (!matchesValue(matchValue, actualValue)) {
                return false;
            }
        }
        return true;
    }

    private static boolean matchesValue(Object matchValue, Object actualValue) {
        if (matchValue instanceof Collection<?> candidates) {
            return candidates.stream().anyMatch(candidate -> equalsIgnoreCase(candidate, actualValue));
        }
        return equalsIgnoreCase(matchValue, actualValue);
    }

    private static boolean equalsIgnoreCase(Object expected, Object actual) {
        if (expected == null || actual == null) return false;
        if (expected instanceof Number || actual instanceof Number) {
            try {
                return new BigDecimal(String.valueOf(expected)).compareTo(new BigDecimal(String.valueOf(actual))) == 0;
            } catch (NumberFormatException ex) {
                return false;
            }
        }
        return String.valueOf(expected).equalsIgnoreCase(String.valueOf(actual));
    }

    private static boolean checkRange(Object actual, Object min, Object max) {
        if (actual == null) {
            return false;
        }
        try {
            BigDecimal actualNum = new BigDecimal(String.valueOf(actual));
            if (min != null && actualNum.compareTo(new BigDecimal(String.valueOf(min))) < 0) {
                return false;
            }
            if (max != null && actualNum.compareTo(new BigDecimal(String.valueOf(max))) > 0) {
                return false;
            }
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }
}

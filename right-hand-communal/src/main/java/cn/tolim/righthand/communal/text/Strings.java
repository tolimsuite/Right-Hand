package cn.tolim.righthand.communal.text;

import cn.tolim.righthand.communal.validation.Validate;

public final class Strings {

    private Strings() {
    }

    public static String maskPhone(String phone) {
        Validate.notNull(phone, "phone");
        if (phone.length() < 7) {
            return "*".repeat(phone.length());
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    public static String maskApiKey(String apiKey) {
        Validate.notNull(apiKey, "apiKey");
        if (apiKey.length() <= 6) {
            return "*".repeat(apiKey.length());
        }
        return apiKey.substring(0, 4)
                + "*".repeat(apiKey.length() - 6)
                + apiKey.substring(apiKey.length() - 2);
    }

    public static String truncate(String value, int maxLength) {
        Validate.notNull(value, "value");
        Validate.range(maxLength, "maxLength", 4, Integer.MAX_VALUE);
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength - 3) + "...";
    }

    public static String toSnakeCase(String value) {
        Validate.notNull(value, "value");
        StringBuilder result = new StringBuilder(value.length() + 8);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (Character.isUpperCase(character)) {
                if (index > 0) {
                    result.append('_');
                }
                result.append(Character.toLowerCase(character));
            } else {
                result.append(character);
            }
        }
        return result.toString();
    }
}

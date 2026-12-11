package cn.tolim.righthand.communal.validation;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.error.ErrorCode;

import java.util.regex.Pattern;

public final class Validate {

    private Validate() {
    }

    public static <T> T notNull(T value, String name) {
        if (value == null) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, name);
        }
        return value;
    }

    public static String notBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, name);
        }
        return value;
    }

    public static String lengthBetween(String value, String name, int min, int max) {
        notNull(value, name);
        if (value.length() < min || value.length() > max) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, name);
        }
        return value;
    }

    public static int range(int value, String name, int min, int max) {
        if (value < min || value > max) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, name);
        }
        return value;
    }

    public static long range(long value, String name, long min, long max) {
        if (value < min || value > max) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, name);
        }
        return value;
    }

    public static String matches(String value, String name, Pattern pattern) {
        notNull(value, name);
        if (!pattern.matcher(value).matches()) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, name);
        }
        return value;
    }

    public static void isTrue(boolean condition, ErrorCode errorCode, Object... arguments) {
        if (!condition) {
            throw new BizException(errorCode, arguments);
        }
    }
}

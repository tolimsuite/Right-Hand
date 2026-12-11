package cn.tolim.righthand.communal.id;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public final class Times {

    private Times() {
    }

    public static String format(Instant instant) {
        return DateTimeFormatter.ISO_INSTANT.format(Validate.notNull(instant, "instant"));
    }

    public static Instant parse(String text) {
        try {
            return Instant.parse(Validate.notBlank(text, "instant"));
        } catch (DateTimeParseException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "instant");
        }
    }

    public static Instant now() {
        return Instant.now();
    }
}

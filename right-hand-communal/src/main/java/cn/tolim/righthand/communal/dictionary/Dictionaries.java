package cn.tolim.righthand.communal.dictionary;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.i18n.Messages;
import cn.tolim.righthand.communal.text.Strings;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class Dictionaries {

    private Dictionaries() {
    }

    public static <E extends Enum<E> & CodedEnum> List<EnumOption> options(Class<E> type) {
        return options(type, Locale.getDefault());
    }

    public static <E extends Enum<E> & CodedEnum> List<EnumOption> options(Class<E> type, Locale locale) {
        Validate.notNull(locale, "locale");
        return Arrays.stream(Validate.notNull(type, "type").getEnumConstants())
                .map(constant -> new EnumOption(constant.code(), Messages.get(locale, labelKey(type, constant.code()))))
                .toList();
    }

    public static <E extends Enum<E> & CodedEnum> E requireCode(Class<E> type, String code) {
        for (E constant : Validate.notNull(type, "type").getEnumConstants()) {
            if (constant.code().equals(code)) {
                return constant;
            }
        }
        throw new BizException(CommunalErrorCode.INVALID_ENUM_CODE, code);
    }

    static String labelKey(Class<?> type, String code) {
        return "enum." + Strings.toSnakeCase(type.getSimpleName()) + "." + code + ".label";
    }
}

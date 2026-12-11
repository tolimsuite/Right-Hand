package cn.tolim.righthand.communal.error;

import cn.tolim.righthand.communal.i18n.Messages;

import java.util.Locale;

public interface ErrorMessageResolver {

    ErrorMessageResolver DEFAULT = (locale, errorCode, arguments) ->
            Messages.getFrom(locale, errorCode.domain().bundleName(), errorCode.messageKey(), arguments);

    String resolve(Locale locale, ErrorCode errorCode, Object... arguments);

    static String formatDefault(ErrorCode errorCode, Object... arguments) {
        return DEFAULT.resolve(Locale.ROOT, errorCode, arguments);
    }
}

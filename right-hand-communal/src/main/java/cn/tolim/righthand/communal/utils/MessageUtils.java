package cn.tolim.righthand.communal.utils;

import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.support.i18n.Messages;

public class MessageUtils {
    public static String message(String code, Object... args) {
        return Messages.get(code, args);
    }

    public static String messageInDefaultLocale(String code) {
        return Messages.get(Constants.DEFAULT_LOCALE, code);
    }
}

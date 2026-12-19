package cn.tolim.righthand.communal.utils;

import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;

public class MessageUtils {
    public static String message(String code, Object... args) {
        MessageSource messageSource = SpringUtils.getBean(MessageSource.class);
        return messageSource.getMessage(code, args, LocaleContextHolder.getLocale());
    }

    public static String messageInDefaultLocale(String code) {
        return SpringUtils.getBean(MessageSource.class).getMessage(code, null, Constants.DEFAULT_LOCALE);
    }
}

package cn.tolim.righthand.communal.integration.sms.utils;

import cn.tolim.righthand.communal.integration.sms.core.SmsTemplateFactory;
import cn.tolim.righthand.communal.integration.sms.entity.SmsResult;
import cn.tolim.righthand.communal.integration.sms.exception.SmsException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class SmsUtils {

    private static SmsTemplateFactory smsTemplateFactory;

    public SmsUtils(SmsTemplateFactory factory) {
        SmsUtils.smsTemplateFactory = factory;
    }

    public static SmsResult send(String phones, String templateId, Map<String, String> param) {
        checkInit();
        return smsTemplateFactory.send(phones, templateId, param);
    }

    public static SmsResult sendCode(String phone, String code) {
        checkInit();
        return smsTemplateFactory.sendCode(phone, code);
    }

    public static void refresh() {
        if (smsTemplateFactory != null) {
            smsTemplateFactory.refresh();
        }
    }

    public static Map<String, String> getCurrentConfig() {
        checkInit();
        return smsTemplateFactory.getCurrentConfig();
    }

    private static void checkInit() {
        if (smsTemplateFactory == null) {
            throw new SmsException(Messages.get("error.communal.integration.sms.utils.sms_utils.1"));
        }
    }
}

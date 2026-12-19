package cn.tolim.righthand.communal.integration.sms.core;

import cn.tolim.righthand.communal.integration.sms.entity.SmsResult;
import java.util.Map;

public interface SmsTemplate {

    SmsResult send(String phones, String templateId, Map<String, String> param);
}

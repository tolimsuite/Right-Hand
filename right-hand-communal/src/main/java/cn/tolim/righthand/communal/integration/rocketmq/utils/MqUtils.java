package cn.tolim.righthand.communal.integration.rocketmq.utils;

import cn.tolim.righthand.communal.integration.rocketmq.core.MqTemplateFactory;
import cn.tolim.righthand.communal.integration.rocketmq.entity.MqResult;
import cn.tolim.righthand.communal.integration.rocketmq.exception.MqException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class MqUtils {

    private static MqTemplateFactory mqTemplateFactory;

    public MqUtils(MqTemplateFactory factory) {
        MqUtils.mqTemplateFactory = factory;
    }

    public static MqResult send(String topic, String tag, String key, String body) {
        checkInit();
        return mqTemplateFactory.send(topic, tag, key, body);
    }

    public static MqResult sendDelay(String topic, String tag, String key, String body, long delayLevel) {
        checkInit();
        return mqTemplateFactory.sendDelay(topic, tag, key, body, delayLevel);
    }

    public static void refresh() {
        if (mqTemplateFactory != null) {
            mqTemplateFactory.refresh();
        }
    }

    public static Map<String, String> getCurrentConfig() {
        checkInit();
        return mqTemplateFactory.getCurrentConfig();
    }

    private static void checkInit() {
        if (mqTemplateFactory == null) {
            throw new MqException(Messages.get("error.communal.integration.rocketmq.utils.mq_utils.1"));
        }
    }
}

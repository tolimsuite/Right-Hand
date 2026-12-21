package cn.tolim.righthand.communal.integration.rocketmq.core;

import cn.tolim.righthand.communal.integration.rocketmq.config.RocketMqConfigManager;
import cn.tolim.righthand.communal.integration.rocketmq.config.properties.RocketMqProperties;
import cn.tolim.righthand.communal.integration.rocketmq.entity.MqResult;
import cn.tolim.righthand.communal.integration.rocketmq.exception.MqException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MqTemplateFactory {

    private final RocketMqConfigManager mqConfigManager;

    private final RocketMqProperties mqProperties;

    private final ObjectProvider<MqTemplate> mqTemplateProvider;

    public MqTemplate getTemplate() {
        if (!mqConfigManager.isEnabled()) {
            throw new MqException(Messages.get("error.communal.integration.rocketmq.core.mq_template_factory.1"));
        }

        String mqType = mqConfigManager.getMqType();

        switch (mqType.toLowerCase()) {
            case "rocketmq":
                MqTemplate template = mqTemplateProvider.getIfAvailable();
                if (Objects.isNull(template)) {
                    log.error(Messages.get("log.communal.integration.rocketmq.core.mq_template_factory.1"));
                    throw new MqException(
                            Messages.get("error.communal.integration.rocketmq.core.mq_template_factory.2"));
                }
                return template;
            case "redis":
                throw new MqException(Messages.get("error.communal.integration.rocketmq.core.mq_template_factory.3"));
            default:
                throw new MqException(Messages.get("error.communal.integration.rocketmq.core.mq_template_factory.4"));
        }
    }

    public MqResult send(String topic, String tag, String key, String body) {
        return getTemplate().send(topic, tag, key, body);
    }

    public MqResult sendDelay(String topic, String tag, String key, String body, long delayLevel) {
        return getTemplate().sendDelay(topic, tag, key, body, delayLevel);
    }

    public void refresh() {
        mqConfigManager.refresh();
        log.info(Messages.get("log.communal.integration.rocketmq.core.mq_template_factory.2"));
    }

    public Map<String, String> getCurrentConfig() {
        return mqConfigManager.getCurrentConfig();
    }
}

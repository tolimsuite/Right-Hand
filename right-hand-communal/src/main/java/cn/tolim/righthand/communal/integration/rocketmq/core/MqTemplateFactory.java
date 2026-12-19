package cn.tolim.righthand.communal.integration.rocketmq.core;

import cn.tolim.righthand.communal.integration.rocketmq.config.RocketMqConfigManager;
import cn.tolim.righthand.communal.integration.rocketmq.config.properties.RocketMqProperties;
import cn.tolim.righthand.communal.integration.rocketmq.entity.MqResult;
import cn.tolim.righthand.communal.integration.rocketmq.exception.MqException;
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
            throw new MqException("消息队列服务未启用");
        }

        String mqType = mqConfigManager.getMqType();

        switch (mqType.toLowerCase()) {
            case "rocketmq":
                MqTemplate template = mqTemplateProvider.getIfAvailable();
                if (Objects.isNull(template)) {
                    log.error("RocketMQ 基础设施未装配（rocketmq.enabled=false），请改回本地模式或部署 RocketMQ");
                    throw new MqException("消息队列未部署");
                }
                return template;
            case "redis":
                throw new MqException("Redis消息队列暂未实现，请选择 RocketMQ");
            default:
                throw new MqException("不支持的消息队列类型: " + mqType);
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
        log.info("消息队列开关配置已刷新");
    }

    public Map<String, String> getCurrentConfig() {
        return mqConfigManager.getCurrentConfig();
    }
}

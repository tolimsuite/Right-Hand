package cn.tolim.righthand.communal.integration.rocketmq.core;

import cn.tolim.righthand.communal.integration.rocketmq.entity.MqResult;

public interface MqTemplate {

    MqResult send(String topic, String tag, String key, String body);

    MqResult sendDelay(String topic, String tag, String key, String body, long delayLevel);
}

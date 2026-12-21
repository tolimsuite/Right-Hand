package cn.tolim.righthand.communal.integration.rocketmq.core;

import cn.tolim.righthand.communal.integration.rocketmq.entity.MqResult;
import cn.tolim.righthand.communal.integration.rocketmq.exception.MqException;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "rocketmq", name = "enabled", havingValue = "true", matchIfMissing = false)
public class RocketMqTemplate implements MqTemplate {

    private final RocketMQTemplate rocketMQTemplate;

    private static final long SEND_TIMEOUT_MS = 5000L;

    @Override
    public MqResult send(String topic, String tag, String key, String body) {
        String destination = topic + ":" + tag;
        Message<String> message =
                MessageBuilder.withPayload(body).setHeader("KEYS", key).build();

        SendResult sendResult;
        try {
            sendResult = rocketMQTemplate.syncSend(destination, message, SEND_TIMEOUT_MS);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.rocketmq.core.rocket_mq_template.1",
                            topic,
                            tag,
                            key,
                            e.getMessage()),
                    e);
            throw new MqException(Messages.get("error.communal.integration.rocketmq.core.rocket_mq_template.1"));
        }

        return evaluateSendResult(sendResult, topic, tag, key, false);
    }

    @Override
    public MqResult sendDelay(String topic, String tag, String key, String body, long delayLevel) {
        String destination = topic + ":" + tag;
        Message<String> message =
                MessageBuilder.withPayload(body).setHeader("KEYS", key).build();

        SendResult sendResult;
        try {
            sendResult = rocketMQTemplate.syncSend(destination, message, SEND_TIMEOUT_MS, (int) delayLevel);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.rocketmq.core.rocket_mq_template.2",
                            topic,
                            tag,
                            key,
                            e.getMessage()),
                    e);
            throw new MqException(Messages.get("error.communal.integration.rocketmq.core.rocket_mq_template.2"));
        }

        return evaluateSendResult(sendResult, topic, tag, key, true);
    }

    private MqResult evaluateSendResult(SendResult sendResult, String topic, String tag, String key, boolean delay) {
        SendStatus status = sendResult.getSendStatus();
        String prefix = delay ? "延迟消息" : "消息";

        switch (status) {
            case SEND_OK:
                log.info(Messages.get(
                        "log.communal.integration.rocketmq.core.rocket_mq_template.3",
                        prefix,
                        sendResult.getMsgId(),
                        topic,
                        tag));
                return MqResult.builder()
                        .success(true)
                        .messageId(sendResult.getMsgId())
                        .topic(topic)
                        .build();

            case FLUSH_SLAVE_TIMEOUT:
            case SLAVE_NOT_AVAILABLE:
                log.warn(Messages.get(
                        "log.communal.integration.rocketmq.core.rocket_mq_template.4",
                        prefix,
                        status,
                        sendResult.getMsgId(),
                        topic,
                        tag,
                        key));
                return MqResult.builder()
                        .success(true)
                        .messageId(sendResult.getMsgId())
                        .topic(topic)
                        .build();

            case FLUSH_DISK_TIMEOUT:
            default:
                log.error(Messages.get(
                        "log.communal.integration.rocketmq.core.rocket_mq_template.5",
                        prefix,
                        status,
                        sendResult.getMsgId(),
                        topic,
                        tag,
                        key));
                throw new MqException(Messages.get("error.communal.integration.rocketmq.core.rocket_mq_template.3"));
        }
    }
}

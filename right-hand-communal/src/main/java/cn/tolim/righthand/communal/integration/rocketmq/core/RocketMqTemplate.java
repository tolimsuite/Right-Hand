package cn.tolim.righthand.communal.integration.rocketmq.core;

import cn.tolim.righthand.communal.integration.rocketmq.entity.MqResult;
import cn.tolim.righthand.communal.integration.rocketmq.exception.MqException;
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
            log.error("消息发送失败: topic={}, tag={}, key={}, error={}", topic, tag, key, e.getMessage(), e);
            throw new MqException("消息发送失败: " + e.getMessage());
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
            log.error("延迟消息发送失败: topic={}, tag={}, key={}, error={}", topic, tag, key, e.getMessage(), e);
            throw new MqException("延迟消息发送失败: " + e.getMessage());
        }

        return evaluateSendResult(sendResult, topic, tag, key, true);
    }

    private MqResult evaluateSendResult(SendResult sendResult, String topic, String tag, String key, boolean delay) {
        SendStatus status = sendResult.getSendStatus();
        String prefix = delay ? "延迟消息" : "消息";

        switch (status) {
            case SEND_OK:
                log.info("{}发送成功: msgId={}, topic={}, tag={}", prefix, sendResult.getMsgId(), topic, tag);
                return MqResult.builder()
                        .success(true)
                        .messageId(sendResult.getMsgId())
                        .topic(topic)
                        .build();

            case FLUSH_SLAVE_TIMEOUT:
            case SLAVE_NOT_AVAILABLE:
                log.warn(
                        "{}发送状态可接受但需告警: status={}, msgId={}, topic={}, tag={}, key={}",
                        prefix,
                        status,
                        sendResult.getMsgId(),
                        topic,
                        tag,
                        key);
                return MqResult.builder()
                        .success(true)
                        .messageId(sendResult.getMsgId())
                        .topic(topic)
                        .build();

            case FLUSH_DISK_TIMEOUT:
            default:
                log.error(
                        "{}发送状态异常，视为失败: status={}, msgId={}, topic={}, tag={}, key={}",
                        prefix,
                        status,
                        sendResult.getMsgId(),
                        topic,
                        tag,
                        key);
                throw new MqException(prefix + "发送状态异常: " + status);
        }
    }
}

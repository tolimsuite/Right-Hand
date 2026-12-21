package cn.tolim.righthand.communal.integration.rocketmq.consumer;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.rocketmq.config.properties.RocketMqProperties;
import cn.tolim.righthand.communal.integration.rocketmq.exception.MqException;
import cn.tolim.righthand.support.i18n.Messages;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.acl.common.AclClientRPCHook;
import org.apache.rocketmq.acl.common.SessionCredentials;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.MessageExt;

@Slf4j
public class RocketMqTestConsumer {

    private static final String TEST_CONSUMER_GROUP = "test_consumer_group";

    private final RocketMqProperties properties;
    private DefaultMQPushConsumer consumer;

    public RocketMqTestConsumer(RocketMqProperties mqProperties) {
        this.properties = mqProperties;
    }

    public String consumeOne(String topic) {
        try {
            if (StrUtil.isNotBlank(properties.getAccessKey())) {
                SessionCredentials credentials =
                        new SessionCredentials(properties.getAccessKey(), properties.getSecretKey());
                consumer = new DefaultMQPushConsumer(TEST_CONSUMER_GROUP, new AclClientRPCHook(credentials));
            } else {
                consumer = new DefaultMQPushConsumer(TEST_CONSUMER_GROUP);
            }
            consumer.setNamesrvAddr(properties.getNameServer());
            consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
            consumer.subscribe(topic, "*");

            AtomicReference<String> result = new AtomicReference<>(null);
            CountDownLatch latch = new CountDownLatch(1);

            consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
                if (!msgs.isEmpty()) {
                    MessageExt msg = msgs.get(0);
                    String body = new String(msg.getBody(), StandardCharsets.UTF_8);
                    log.info(Messages.get(
                            "log.communal.integration.rocketmq.consumer.rocket_mq_test_consumer.1", msg.getMsgId()));
                    result.set(body);
                    latch.countDown();
                }
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            });

            consumer.start();
            log.info(Messages.get("log.communal.integration.rocketmq.consumer.rocket_mq_test_consumer.2", topic));

            latch.await(10, TimeUnit.SECONDS);

            if (result.get() == null) {
                log.warn(Messages.get("log.communal.integration.rocketmq.consumer.rocket_mq_test_consumer.3", topic));
            }
            return result.get();
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.rocketmq.consumer.rocket_mq_test_consumer.4", e.getMessage()),
                    e);
            throw new MqException(
                    Messages.get("error.communal.integration.rocketmq.consumer.rocket_mq_test_consumer.1"));
        }
    }

    public void close() {
        if (consumer != null) {
            consumer.shutdown();
            log.info(Messages.get("log.communal.integration.rocketmq.consumer.rocket_mq_test_consumer.5"));
        }
    }
}

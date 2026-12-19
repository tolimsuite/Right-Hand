package cn.tolim.righthand.communal.integration.rocketmq.controller;

import cn.tolim.righthand.communal.integration.rocketmq.config.RocketMqConfigManager;
import cn.tolim.righthand.communal.integration.rocketmq.config.properties.RocketMqProperties;
import cn.tolim.righthand.communal.integration.rocketmq.consumer.RocketMqTestConsumer;
import cn.tolim.righthand.communal.integration.rocketmq.core.MqTemplateFactory;
import cn.tolim.righthand.communal.integration.rocketmq.entity.MqResult;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mq/config")
public class RocketMqConfigController {

    @Autowired
    private MqTemplateFactory mqTemplateFactory;

    @Autowired
    private RocketMqConfigManager mqConfigManager;

    @Autowired
    private RocketMqProperties mqProperties;

    @PreAuthorize("@ss.hasPermi('mq:config:refresh')")
    @PostMapping("/refresh")
    public AjaxResult refresh() {
        mqTemplateFactory.refresh();
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('mq:config:query')")
    @GetMapping("/current")
    public AjaxResult getCurrentConfig() {
        Map<String, String> config = mqTemplateFactory.getCurrentConfig();
        return AjaxResult.success(config);
    }

    private static final String TEST_TOPIC = "RIGHT_HAND_TEST_TOPIC";
    private static final String TEST_BODY = "右手 AI RocketMQ连接测试消息";

    @PreAuthorize("@ss.hasPermi('mq:config:test')")
    @PostMapping("/testSend")
    public AjaxResult testSend() {
        String testKey = "test_" + UUID.randomUUID().toString().substring(0, 8);
        String testBody = TEST_BODY + " [testKey=" + testKey + "]";

        MqResult sendResult;
        try {
            sendResult = mqTemplateFactory.send(TEST_TOPIC, "test", testKey, testBody);
        } catch (Exception e) {
            return AjaxResult.error("发送失败: " + e.getMessage());
        }

        RocketMqTestConsumer testConsumer = new RocketMqTestConsumer(mqProperties);
        try {
            String consumedBody = testConsumer.consumeOne(TEST_TOPIC);

            if (consumedBody != null && consumedBody.contains(testKey)) {
                return AjaxResult.success("连接正常 - 发送并消费成功，messageId: " + sendResult.getMessageId());
            }
            if (consumedBody != null) {
                return AjaxResult.success(
                        "发送成功(messageId: " + sendResult.getMessageId() + ")，消费到其他消息: " + consumedBody);
            }
            return AjaxResult.success(
                    "发送成功(messageId: " + sendResult.getMessageId() + ")，但消费超时未收到消息（可能Topic不存在或消费者Group尚未初始化）");
        } finally {
            testConsumer.close();
        }
    }
}

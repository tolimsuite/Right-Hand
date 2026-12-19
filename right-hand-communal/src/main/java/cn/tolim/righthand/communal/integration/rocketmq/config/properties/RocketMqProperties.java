package cn.tolim.righthand.communal.integration.rocketmq.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "rocketmq")
public class RocketMqProperties {

    private String nameServer;

    private String accessKey;

    private String secretKey;

    private Producer producer = new Producer();

    public String getProducerGroup() {
        return producer != null ? producer.getGroup() : null;
    }

    public Integer getSendMsgTimeout() {
        return producer != null ? producer.getSendMessageTimeout() : null;
    }

    public Integer getMaxMessageSize() {
        return producer != null ? producer.getMaxMessageSize() : null;
    }

    public Integer getRetryTimesWhenSendFailed() {
        return producer != null ? producer.getRetryTimesWhenSendFailed() : null;
    }

    public Integer getRetryTimesWhenSendAsyncFailed() {
        return producer != null ? producer.getRetryTimesWhenSendAsyncFailed() : null;
    }

    @Data
    public static class Producer {

        private String group;

        private Integer sendMessageTimeout = 3000;

        private Integer maxMessageSize = 4194304;

        private Integer retryTimesWhenSendFailed = 2;

        private Integer retryTimesWhenSendAsyncFailed = 2;
    }
}

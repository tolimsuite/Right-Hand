package cn.tolim.righthand.communal.integration.rocketmq.entity;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MqResult {

    private boolean success;

    private String messageId;

    private String topic;

    private String errorMessage;
}

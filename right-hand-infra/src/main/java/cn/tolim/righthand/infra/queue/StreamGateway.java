package cn.tolim.righthand.infra.queue;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

public interface StreamGateway {

    void ensureGroup(String stream, String group);

    String append(String stream, Map<String, String> fields);

    Optional<StreamMessage> readOne(String stream, String group, String consumer, Duration block);

    void acknowledge(String stream, String group, String receiptHandle);

    record StreamMessage(String receiptHandle, Map<String, String> fields) {
    }
}

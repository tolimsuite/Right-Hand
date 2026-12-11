package cn.tolim.righthand.infra.queue;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.domain.task.TaskQueue;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

public final class RedisStreamTaskQueue implements TaskQueue {

    private static final String TASK_ID_FIELD = "taskId";

    private final StreamGateway gateway;
    private final String stream;
    private final String group;
    private final String consumer;
    private final Duration pollTimeout;

    public RedisStreamTaskQueue(StreamGateway gateway, String stream, String group, String consumer,
                                Duration pollTimeout) {
        this.gateway = Validate.notNull(gateway, "gateway");
        this.stream = Validate.notBlank(stream, "stream");
        this.group = Validate.notBlank(group, "group");
        this.consumer = Validate.notBlank(consumer, "consumer");
        this.pollTimeout = Validate.notNull(pollTimeout, "pollTimeout");
        Validate.isTrue(!pollTimeout.isNegative(), CommunalErrorCode.INVALID_ARGUMENT, "pollTimeout");
    }

    @Override
    public void enqueue(Id taskId) {
        Validate.notNull(taskId, "taskId");
        gateway.ensureGroup(stream, group);
        gateway.append(stream, Map.of(TASK_ID_FIELD, taskId.value()));
    }

    @Override
    public Optional<TaskMessage> poll() {
        gateway.ensureGroup(stream, group);
        return gateway.readOne(stream, group, consumer, pollTimeout)
                .map(record -> new TaskMessage(record.receiptHandle(),
                        Id.of(record.fields().get(TASK_ID_FIELD))));
    }

    @Override
    public void acknowledge(TaskMessage message) {
        Validate.notNull(message, "message");
        gateway.acknowledge(stream, group, message.receiptHandle());
    }
}

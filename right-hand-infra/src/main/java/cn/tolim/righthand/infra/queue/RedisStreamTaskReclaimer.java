package cn.tolim.righthand.infra.queue;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.domain.task.TaskReclaimer;

import java.time.Duration;
import java.util.List;

public final class RedisStreamTaskReclaimer implements TaskReclaimer {

    private static final String TASK_ID_FIELD = "taskId";

    private final StreamGateway gateway;
    private final String stream;
    private final String group;
    private final String consumer;

    public RedisStreamTaskReclaimer(StreamGateway gateway, String stream, String group, String consumer) {
        this.gateway = Validate.notNull(gateway, "gateway");
        this.stream = Validate.notBlank(stream, "stream");
        this.group = Validate.notBlank(group, "group");
        this.consumer = Validate.notBlank(consumer, "consumer");
    }

    @Override
    public List<TaskMessage> reclaimStale(Duration minIdle, int count) {
        Validate.notNull(minIdle, "minIdle");
        Validate.isTrue(!minIdle.isNegative(), CommunalErrorCode.INVALID_ARGUMENT, "minIdle");
        Validate.range(count, "count", 1, Integer.MAX_VALUE);
        gateway.ensureGroup(stream, group);
        return gateway.reclaim(stream, group, consumer, minIdle, count).stream()
                .map(record -> new TaskMessage(record.receiptHandle(),
                        Id.of(record.fields().get(TASK_ID_FIELD))))
                .toList();
    }

    @Override
    public void acknowledge(TaskMessage message) {
        Validate.notNull(message, "message");
        gateway.acknowledge(stream, group, message.receiptHandle());
    }
}

package cn.tolim.righthand.application.core.rps.queue;

import cn.tolim.righthand.application.core.rps.dto.ExtractTaskMessage;
import cn.tolim.righthand.communal.integration.rocketmq.core.MqTemplateFactory;
import cn.tolim.righthand.communal.integration.rocketmq.entity.MqResult;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MqTaskDispatchExecutor implements TaskDispatchExecutor {
    public static final String MODE = "MQ";

    private static final String MQ_TOPIC = "ASSET_EXTRACT_TOPIC";
    private static final String MQ_TAG_EXTRACT = "extract";
    private static final String MQ_TAG_IMAGE_UPSCALE = "image_upscale";
    private static final String TASK_TYPE_IMAGE_UPSCALE = "image_upscale";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private MqTemplateFactory mqTemplateFactory;

    @Override
    public String dispatchMode() {
        return MODE;
    }

    @Override
    public boolean dispatch(QueuedTaskContext ctx) {
        Long taskId = ctx.getTaskId();
        try {
            ExtractTaskMessage message = ExtractTaskMessage.builder()
                    .taskId(taskId)
                    .projectId(ctx.getProjectId())
                    .episodeId(ctx.getEpisodeId())
                    .userId(ctx.getUserId())
                    .modelCode(ctx.getModelCode())
                    .taskType(ctx.getTaskType())
                    .dispatchToken(ctx.getDispatchToken())
                    .build();
            String body = OBJECT_MAPPER.writeValueAsString(message);
            String tag = TASK_TYPE_IMAGE_UPSCALE.equals(ctx.getTaskType()) ? MQ_TAG_IMAGE_UPSCALE : MQ_TAG_EXTRACT;
            MqResult result = mqTemplateFactory.send(MQ_TOPIC, tag, String.valueOf(taskId), body);
            log.info(Messages.get(
                    "log.application_core.rps.queue.mq_task_dispatch_executor.1",
                    taskId,
                    ctx.getTaskType(),
                    result.getMessageId()));
            return true;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.mq_task_dispatch_executor.2", taskId), e);
            return false;
        }
    }
}

package cn.tolim.righthand.application.core.generation.listener;

import cn.tolim.righthand.application.core.generation.service.GenerationConversationStore;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class GenerationConversationTaskListener {
    private final IMediaGenerationService mediaGenerationService;
    private final GenerationConversationStore conversationStore;

    @EventListener
    public void onCompleted(MediaTaskCompletedEvent event) {
        synchronize(event.getTaskId());
    }

    @EventListener
    public void onOssPersisted(MediaTaskOssPersistedEvent event) {
        synchronize(event.getTaskId());
    }

    public void reconcilePending() {
        for (Long taskId : conversationStore.pendingTaskIds(100)) synchronize(taskId);
    }

    private void synchronize(Long taskId) {
        try {
            MediaTaskResponse task = mediaGenerationService.queryTaskLocal(taskId);
            conversationStore.complete(task);
        } catch (RuntimeException error) {
            log.error(
                    Messages.get(
                            "log.application_core.generation.listener.generation_conversation_task_listener.1", taskId),
                    error);
        }
    }
}

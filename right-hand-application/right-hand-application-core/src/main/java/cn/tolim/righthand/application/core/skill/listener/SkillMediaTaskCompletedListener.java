package cn.tolim.righthand.application.core.skill.listener;

import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.skill.service.ISkillInvocationService;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SkillMediaTaskCompletedListener {

    private final ISkillInvocationService skillInvocationService;

    @EventListener
    public void onCompleted(MediaTaskCompletedEvent event) {
        if (event == null || event.getTaskId() == null) {
            return;
        }
        try {
            skillInvocationService.reconcileMediaTask(event.getTaskId());
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.skill.listener.skill_media_task_completed_listener.1",
                            event.getTaskId(),
                            e.getClass().getSimpleName()),
                    e);
        }
    }
}

package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.platform.service.IRightHandImageModerationLogService;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component("moderationLogTask")
public class ModerationLogTask {

    @Autowired
    private IRightHandImageModerationLogService rightHandImageModerationLogService;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public void cleanExpired() {
        if (!running.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.moderation_log_task.1"));
            return;
        }
        try {
            int count = rightHandImageModerationLogService.cleanExpired();
            if (count > 0) {
                log.info(Messages.get("log.application_quartz.task.moderation_log_task.2", count));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.application_quartz.task.moderation_log_task.3"), e);
        } finally {
            running.set(false);
        }
    }
}

package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.modelhealth.service.ModelHealthArchiveService;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component("modelHealthTask")
public class ModelHealthTask {

    private static final int DEFAULT_KEEP_DAYS = 30;

    @Autowired
    private ModelHealthArchiveService modelHealthArchiveService;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public void archive() {
        archive(DEFAULT_KEEP_DAYS);
    }

    public void archive(Integer keepDays) {
        if (!running.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.model_health_task.1"));
            return;
        }
        try {
            int days = keepDays != null && keepDays > 0 ? keepDays : DEFAULT_KEEP_DAYS;
            int archived = modelHealthArchiveService.archiveAndCleanup(days);
            if (archived > 0) {
                log.info(Messages.get("log.application_quartz.task.model_health_task.2", days, archived));
            }
        } finally {
            running.set(false);
        }
    }
}

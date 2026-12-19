package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.modelhealth.service.ModelHealthArchiveService;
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
            log.debug("模型健康统计归档上一轮仍在执行，跳过本次触发");
            return;
        }
        try {
            int days = keepDays != null && keepDays > 0 ? keepDays : DEFAULT_KEEP_DAYS;
            int archived = modelHealthArchiveService.archiveAndCleanup(days);
            if (archived > 0) {
                log.info("模型健康统计归档完成, keepDays={}, archived={}", days, archived);
            }
        } finally {
            running.set(false);
        }
    }
}

package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component("extractZombieReclaimTask")
public class ExtractZombieReclaimTask {

    @Autowired
    private IAssetExtractService assetExtractService;

    private final AtomicBoolean running = new AtomicBoolean(false);

    private static final int DEFAULT_STALE_MINUTES = 0;
    private static final int DEFAULT_BATCH_SIZE = 50;

    public void reclaim() {
        reclaim(DEFAULT_STALE_MINUTES, DEFAULT_BATCH_SIZE);
    }

    public void reclaim(Integer staleMinutes) {
        reclaim(staleMinutes, DEFAULT_BATCH_SIZE);
    }

    public void reclaim(Integer staleMinutes, Integer batchSize) {
        if (!running.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.extract_zombie_reclaim_task.1"));
            return;
        }
        try {
            int stale = staleMinutes != null && staleMinutes > 0 ? staleMinutes : 0;
            int limit = batchSize != null && batchSize > 0 ? batchSize : DEFAULT_BATCH_SIZE;
            int reclaimed = assetExtractService.reclaimZombieExtractTasks(stale, limit);
            if (reclaimed > 0) {
                log.info(Messages.get("log.application_quartz.task.extract_zombie_reclaim_task.2", reclaimed, stale));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.application_quartz.task.extract_zombie_reclaim_task.3"), e);
        } finally {
            running.set(false);
        }
    }
}

package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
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
            log.debug("提取僵尸任务清理上一轮仍在执行，跳过本次触发");
            return;
        }
        try {
            int stale = staleMinutes != null && staleMinutes > 0 ? staleMinutes : 0;
            int limit = batchSize != null && batchSize > 0 ? batchSize : DEFAULT_BATCH_SIZE;
            int reclaimed = assetExtractService.reclaimZombieExtractTasks(stale, limit);
            if (reclaimed > 0) {
                log.info("提取僵尸任务清理完成, reclaimed={}, callerStaleMinutes={}", reclaimed, stale);
            }
        } catch (Exception e) {
            log.error("提取僵尸任务清理异常", e);
        } finally {
            running.set(false);
        }
    }
}

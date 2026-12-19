package cn.tolim.righthand.apps.runner;

import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Order(100)
public class ExtractZombieStartupRunner implements ApplicationRunner {
    @Autowired
    private IAssetExtractService assetExtractService;

    private static final int STARTUP_STALE_MINUTES = 0;
    private static final int STARTUP_BATCH_SIZE = 200;

    @org.springframework.beans.factory.annotation.Value("${right-hand.taskq.restart-clear-leases:false}")
    private boolean restartClearLeases;

    @Override
    public void run(ApplicationArguments args) {
        try {
            int resetCount = assetExtractService.resetLeaselessProcessingTasks(STARTUP_BATCH_SIZE, restartClearLeases);
            if (resetCount > 0) {
                log.warn("[启动自愈] 重启即时重置: 处理了 {} 条 PROCESSING 僵死任务", resetCount);
            } else {
                log.info("[启动自愈] 重启即时重置: 无 PROCESSING 僵死任务");
            }
        } catch (Exception e) {
            log.error("[启动自愈] 重启即时重置异常（不影响启动）", e);
        }

        try {
            int resetPendingQueued = assetExtractService.resetStartupPendingQueuedTasks(STARTUP_BATCH_SIZE);
            if (resetPendingQueued > 0) {
                log.warn("[启动自愈] 启动即时回收: 处理了 {} 条 PENDING/QUEUED 遗留任务", resetPendingQueued);
            } else {
                log.info("[启动自愈] 启动即时回收: 无 PENDING/QUEUED 遗留任务");
            }
        } catch (Exception e) {
            log.error("[启动自愈] 启动即时回收 PENDING/QUEUED 异常（不影响启动）", e);
        }

        try {
            int reclaimed = assetExtractService.reclaimZombieExtractTasks(STARTUP_STALE_MINUTES, STARTUP_BATCH_SIZE);
            if (reclaimed > 0) {
                log.warn("[启动自愈] 应用启动自愈: 清理了 {} 条僵尸提取任务", reclaimed);
            } else {
                log.info("[启动自愈] 应用启动自愈: 无僵尸提取任务");
            }
        } catch (Exception e) {
            log.error("[启动自愈] 应用启动自愈异常（不影响启动）", e);
        }
    }
}

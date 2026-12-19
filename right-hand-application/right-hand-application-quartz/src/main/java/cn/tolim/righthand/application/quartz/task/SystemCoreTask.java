package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.rps.queue.TaskLeaseManager;
import cn.tolim.righthand.application.core.rps.queue.TaskQueueService;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component("systemCoreTask")
public class SystemCoreTask {

    @Autowired
    private TaskQueueService taskQueueService;

    @Autowired
    private TaskLeaseManager taskLeaseManager;

    @Autowired
    private IAssetExtractService assetExtractService;

    private static final int DEFAULT_RECLAIM_BATCH = 200;

    private final AtomicBoolean reclaimRunning = new AtomicBoolean(false);

    public void queueDispatchTick() {
        try {
            taskQueueService.triggerDispatch();
        } catch (Exception e) {
            log.warn("任务队列调度拍触发异常", e);
        }
    }

    public void leaseHeartbeat() {
        try {
            taskLeaseManager.heartbeat();
        } catch (Exception e) {
            log.warn("执行租约心跳异常", e);
        }
    }

    public void reapLeaselessProcessing() {
        reapLeaselessProcessing(DEFAULT_RECLAIM_BATCH);
    }

    public void reapLeaselessProcessing(Integer batchSize) {
        if (!reclaimRunning.compareAndSet(false, true)) {
            log.debug("租约失活僵尸回收上一轮仍在执行，跳过本次触发");
            return;
        }
        try {
            int limit = batchSize != null && batchSize > 0 ? batchSize : DEFAULT_RECLAIM_BATCH;
            int reset = assetExtractService.resetLeaselessProcessingTasks(limit, false);
            if (reset > 0) {
                log.warn("回收租约失活的 PROCESSING 僵尸任务: {} 条", reset);
            }
        } catch (Exception e) {
            log.error("租约失活僵尸任务回收异常", e);
        } finally {
            reclaimRunning.set(false);
        }
    }
}

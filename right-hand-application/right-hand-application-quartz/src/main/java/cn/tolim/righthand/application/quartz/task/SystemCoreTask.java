package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.rps.queue.TaskLeaseManager;
import cn.tolim.righthand.application.core.rps.queue.TaskQueueService;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.support.i18n.Messages;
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
            log.warn(Messages.get("log.application_quartz.task.system_core_task.1"), e);
        }
    }

    public void leaseHeartbeat() {
        try {
            taskLeaseManager.heartbeat();
        } catch (Exception e) {
            log.warn(Messages.get("log.application_quartz.task.system_core_task.2"), e);
        }
    }

    public void reapLeaselessProcessing() {
        reapLeaselessProcessing(DEFAULT_RECLAIM_BATCH);
    }

    public void reapLeaselessProcessing(Integer batchSize) {
        if (!reclaimRunning.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.system_core_task.3"));
            return;
        }
        try {
            int limit = batchSize != null && batchSize > 0 ? batchSize : DEFAULT_RECLAIM_BATCH;
            int reset = assetExtractService.resetLeaselessProcessingTasks(limit, false);
            if (reset > 0) {
                log.warn(Messages.get("log.application_quartz.task.system_core_task.4", reset));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.application_quartz.task.system_core_task.5"), e);
        } finally {
            reclaimRunning.set(false);
        }
    }
}

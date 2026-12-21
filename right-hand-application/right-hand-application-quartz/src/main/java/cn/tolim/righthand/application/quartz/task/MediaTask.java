package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.billing.service.AssistantBillingBudgetRecoveryService;
import cn.tolim.righthand.application.core.billing.service.BillingFacadeService;
import cn.tolim.righthand.application.core.media.reconciliation.MediaSubmissionReconciliationService;
import cn.tolim.righthand.application.core.media.service.IMediaBillingService;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.TaskDispatchService;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component("mediaTask")
public class MediaTask {

    @Autowired
    private IMediaGenerationService mediaGenerationService;

    @Autowired
    private TaskDispatchService taskDispatchService;

    @Autowired
    private MediaSubmissionReconciliationService mediaSubmissionReconciliationService;

    @Autowired
    private IMediaBillingService mediaBillingService;

    @Autowired
    private AssistantBillingBudgetRecoveryService assistantBillingBudgetRecoveryService;

    @Autowired
    private cn.tolim.righthand.application.core.media.provider.impl.TencentMediaTemporaryCleanup
            tencentMediaTemporaryCleanup;

    @Autowired
    private BillingFacadeService billingFacadeService;

    private final AtomicBoolean dispatchRunning = new AtomicBoolean(false);
    private final AtomicBoolean compensateRunning = new AtomicBoolean(false);
    private final AtomicBoolean billingCompensateRunning = new AtomicBoolean(false);
    private final AtomicBoolean ossCompensateRunning = new AtomicBoolean(false);
    private final AtomicBoolean extraChargeRunning = new AtomicBoolean(false);

    public void dispatch() {
        dispatch(50);
    }

    public void dispatch(Integer batchSize) {
        if (!dispatchRunning.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.media_task.1"));
            return;
        }
        try {
            int limit = batchSize != null && batchSize > 0 ? batchSize : 50;

            int submissionReconciled = mediaSubmissionReconciliationService.reconcileDueSubmissions(limit);
            int polled = taskDispatchService.dispatchDueTasks(limit);

            int expired = taskDispatchService.transitionExpiredCallbacks(limit);

            int reconciled = taskDispatchService.closeTimeoutTasks(limit);

            int staleClosed = taskDispatchService.closeStaleUnsubmittedTasks(limit);

            int queuedDrained = mediaGenerationService.drainQueuedCompensate(limit);

            if (submissionReconciled > 0
                    || polled > 0
                    || expired > 0
                    || reconciled > 0
                    || staleClosed > 0
                    || queuedDrained > 0) {
                log.info(Messages.get(
                        "log.application_quartz.task.media_task.2",
                        polled,
                        expired,
                        reconciled,
                        staleClosed,
                        queuedDrained));
            }
        } finally {
            dispatchRunning.set(false);
        }
    }

    public void compensate() {
        compensate(50);
    }

    public void compensate(Integer batchSize) {
        if (!compensateRunning.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.media_task.3"));
            return;
        }
        try {
            int handled = mediaGenerationService.compensateProcessingTasks(batchSize);
            if (handled > 0) {
                log.info(Messages.get("log.application_quartz.task.media_task.4", handled));
            }
        } finally {
            compensateRunning.set(false);
        }
    }

    public void billingCompensate() {
        billingCompensate(50);
    }

    public void billingCompensate(Integer batchSize) {
        if (!billingCompensateRunning.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.media_task.5"));
            return;
        }
        try {
            int limit = batchSize != null && batchSize > 0 ? batchSize : 50;
            int legacyHandled = mediaBillingService.retryStaleBillings(limit);
            int budgetHandled = assistantBillingBudgetRecoveryService.reconcileTerminalMediaTasks(limit);
            if (legacyHandled > 0 || budgetHandled > 0) {
                log.info(
                        "media billing recovery completed, legacyHandled={}, budgetHandled={}",
                        legacyHandled,
                        budgetHandled);
            }
        } finally {
            billingCompensateRunning.set(false);
        }
    }

    public void extraChargeCompensate() {
        extraChargeCompensate(50);
    }

    public void extraChargeCompensate(Integer batchSize) {
        if (!extraChargeRunning.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.media_task.6"));
            return;
        }
        try {
            int limit = batchSize != null && batchSize > 0 ? batchSize : 50;
            int handled = billingFacadeService.retryPartialExtraCharges(limit);
            if (handled > 0) {
                log.info(Messages.get("log.application_quartz.task.media_task.7", handled));
            }
        } finally {
            extraChargeRunning.set(false);
        }
    }

    public void ossCompensate() {
        ossCompensate(50);
    }

    public void ossCompensate(Integer batchSize) {
        if (!ossCompensateRunning.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.media_task.8"));
            return;
        }
        try {
            int limit = batchSize != null && batchSize > 0 ? batchSize : 50;
            int handled = mediaGenerationService.compensateOssPersistence(limit);
            if (handled > 0) {
                log.info(Messages.get("log.application_quartz.task.media_task.9", handled));
            }
        } finally {
            tencentMediaTemporaryCleanup.runOnce(batchSize != null && batchSize > 0 ? batchSize : 50);
            ossCompensateRunning.set(false);
        }
    }
}

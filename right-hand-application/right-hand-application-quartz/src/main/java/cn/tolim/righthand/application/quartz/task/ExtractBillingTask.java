package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component("extractBillingTask")
public class ExtractBillingTask {

    @Autowired
    private IExtractBillingService extractBillingService;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean extraChargeRunning = new AtomicBoolean(false);

    public void compensate() {
        compensate(50);
    }

    public void compensate(Integer batchSize) {
        if (!running.compareAndSet(false, true)) {
            log.debug("提取计费补偿上一轮仍在执行，跳过本次触发");
            return;
        }
        try {
            int limit = batchSize != null && batchSize > 0 ? batchSize : 50;
            int handled = extractBillingService.retryStaleFrozenBillings(limit);
            if (handled > 0) {
                log.info("提取计费补偿完成, handled={}", handled);
            }
        } finally {
            running.set(false);
        }
    }

    public void extraChargeCompensate() {
        extraChargeCompensate(50);
    }

    public void extraChargeCompensate(Integer batchSize) {
        if (!extraChargeRunning.compareAndSet(false, true)) {
            log.debug("提取TOKEN追补上一轮仍在执行，跳过本次触发");
            return;
        }
        try {
            int limit = batchSize != null && batchSize > 0 ? batchSize : 50;
            int handled = extractBillingService.retryPartialExtraCharges(limit);
            if (handled > 0) {
                log.info("提取TOKEN追补完成, handled={}", handled);
            }
        } finally {
            extraChargeRunning.set(false);
        }
    }
}

package cn.tolim.righthand.apps.runner;

import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.support.i18n.Messages;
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
                log.warn(Messages.get("log.apps.runner.extract_zombie_startup_runner.1", resetCount));
            } else {
                log.info(Messages.get("log.apps.runner.extract_zombie_startup_runner.2"));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.apps.runner.extract_zombie_startup_runner.3"), e);
        }

        try {
            int resetPendingQueued = assetExtractService.resetStartupPendingQueuedTasks(STARTUP_BATCH_SIZE);
            if (resetPendingQueued > 0) {
                log.warn(Messages.get("log.apps.runner.extract_zombie_startup_runner.4", resetPendingQueued));
            } else {
                log.info(Messages.get("log.apps.runner.extract_zombie_startup_runner.5"));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.apps.runner.extract_zombie_startup_runner.6"), e);
        }

        try {
            int reclaimed = assetExtractService.reclaimZombieExtractTasks(STARTUP_STALE_MINUTES, STARTUP_BATCH_SIZE);
            if (reclaimed > 0) {
                log.warn(Messages.get("log.apps.runner.extract_zombie_startup_runner.7", reclaimed));
            } else {
                log.info(Messages.get("log.apps.runner.extract_zombie_startup_runner.8"));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.apps.runner.extract_zombie_startup_runner.9"), e);
        }
    }
}

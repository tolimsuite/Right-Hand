package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.rps.cleanup.IAssetTombstoneCleanupService;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component("assetCleanupTask")
public class AssetCleanupTask {
    @Autowired
    private IAssetTombstoneCleanupService cleanupService;

    public void cleanExpired() {
        try {
            cleanupService.cleanExpired();
        } catch (Exception e) {
            log.error(Messages.get("log.application_quartz.task.asset_cleanup_task.1"), e);
        }
    }
}

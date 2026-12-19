package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.rps.cleanup.IAssetTombstoneCleanupService;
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
            log.error("自动覆盖资产墓碑清理任务异常", e);
        }
    }
}

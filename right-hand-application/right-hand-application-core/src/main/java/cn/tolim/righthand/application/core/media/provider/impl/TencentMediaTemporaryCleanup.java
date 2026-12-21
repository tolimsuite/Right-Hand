package cn.tolim.righthand.application.core.media.provider.impl;

import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class TencentMediaTemporaryCleanup {
    private final MediaTaskFileRegistry registry;
    private final TencentCiCosMediaGateway gateway;
    private final cn.tolim.righthand.communal.tencent.TencentMediaCosConfigManager configManager;

    public int runOnce(int batchSize) {
        int cleaned = 0;
        TencentCiCosMediaGateway.Session ci = null;
        TencentCiCosMediaGateway.Session mps = null;
        try {
            for (MediaTaskFileRegistry.TemporaryFile file : registry.pendingCleanup(batchSize)) {
                var ciConfig = configManager.current();
                boolean isCi =
                        file.region().equals(ciConfig.region()) && file.bucket().equals(ciConfig.bucketName());
                TencentCiCosMediaGateway.Session session;
                if (isCi) {
                    if (ci == null) ci = gateway.open();
                    session = ci;
                } else {
                    if (mps == null) mps = gateway.openForMps();
                    session = mps;
                }
                if (!session.region().equals(file.region()) || !session.bucket().equals(file.bucket())) {
                    log.warn(Messages.get(
                            "log.application_core.media.provider.impl.tencent_media_temporary_cleanup.1",
                            file.token(),
                            file.objectKey()));
                    continue;
                }
                if (session.deleteQuietly(file.objectKey())) {
                    registry.cleaned(file.token(), file.objectKey());
                    cleaned++;
                }
            }
        } catch (RuntimeException ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.impl.tencent_media_temporary_cleanup.2",
                    ex.getClass().getSimpleName()));
        } finally {
            if (ci != null) ci.close();
            if (mps != null) mps.close();
        }
        return cleaned;
    }
}

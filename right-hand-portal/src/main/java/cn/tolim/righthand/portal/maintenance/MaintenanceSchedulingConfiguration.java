package cn.tolim.righthand.portal.maintenance;

import cn.tolim.righthand.canvas.transfer.ChunkedUploadService;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.infra.asset.AssetGcService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "right-hand.maintenance.enabled", havingValue = "true", matchIfMissing = true)
public class MaintenanceSchedulingConfiguration {

    @Bean
    public AssetGcService assetGcService(AssetRepository assetRepository, ObjectStorage objectStorage) {
        return new AssetGcService(assetRepository, objectStorage, Clock.systemUTC());
    }

    @Bean
    public MaintenanceJobs maintenanceJobs(AssetGcService assetGcService,
                                           ChunkedUploadService chunkedUploadService,
                                           @Value("${right-hand.maintenance.asset-gc-retention:24h}")
                                           Duration assetGcRetention,
                                           @Value("${right-hand.maintenance.asset-gc-batch:200}")
                                           int assetGcBatchSize) {
        return new MaintenanceJobs(assetGcService, chunkedUploadService, Clock.systemUTC(), assetGcRetention,
                assetGcBatchSize);
    }
}

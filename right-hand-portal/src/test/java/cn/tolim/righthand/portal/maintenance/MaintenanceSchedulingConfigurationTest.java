package cn.tolim.righthand.portal.maintenance;

import cn.tolim.righthand.canvas.transfer.ChunkedUploadService;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class MaintenanceSchedulingConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context ->
                    context.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
            .withUserConfiguration(MaintenanceSchedulingConfiguration.class)
            .withBean(AssetRepository.class, () -> mock(AssetRepository.class))
            .withBean(ObjectStorage.class, () -> mock(ObjectStorage.class))
            .withBean(ChunkedUploadService.class, () -> mock(ChunkedUploadService.class));

    @Test
    void registersTheMaintenanceJobsByDefault() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(MaintenanceJobs.class);
            assertThat(context).hasBean("assetGcService");
        });
    }

    @Test
    void staysOffWhenMaintenanceIsDisabled() {
        runner.withPropertyValues("right-hand.maintenance.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(MaintenanceJobs.class);
                    assertThat(context).doesNotHaveBean("assetGcService");
                });
    }
}

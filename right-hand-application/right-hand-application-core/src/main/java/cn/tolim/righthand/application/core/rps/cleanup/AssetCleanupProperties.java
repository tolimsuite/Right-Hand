package cn.tolim.righthand.application.core.rps.cleanup;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@Component
@ConfigurationProperties(prefix = "right-hand.asset-cleanup")
public class AssetCleanupProperties {
    private boolean enabled = true;

    @Min(1)
    @Max(3650)
    private int retentionDays = 7;

    @Min(1)
    @Max(1000)
    private int batchSize = 200;
}

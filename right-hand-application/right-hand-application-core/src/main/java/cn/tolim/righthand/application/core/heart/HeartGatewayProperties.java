package cn.tolim.righthand.application.core.heart;

import jakarta.validation.constraints.Min;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@Component
@ConfigurationProperties(prefix = "right-hand.heart")
public class HeartGatewayProperties {
    private boolean enabled = false;

    private String baseUrl = "";

    private String serviceToken = "";

    private String tenantId = "right-hand";

    @Min(100)
    private int connectTimeoutMillis = 3000;

    @Min(100)
    private int requestTimeoutMillis = 60000;

    /**
     * Generation is synchronous on Heart and may wait for an asynchronous upstream media job.
     * Keep this above Heart's TokenHub poll timeout (30 minutes by default), not the short control timeout.
     */
    @Min(100)
    private int generationTimeoutMillis = 1900000;

    public String relayBaseUrl(String routeKey) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String encoded = URLEncoder.encode(routeKey == null ? "" : routeKey.trim(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        return base + "/api/v1/upstream/" + encoded;
    }
}

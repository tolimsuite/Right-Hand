package cn.tolim.righthand.application.core.tokendance.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "right-hand.tokendance.account")
public class TokenDanceAccountProperties {
    private String portalBaseUrl = "https://tokendance.space";
    private int httpTimeoutMillis = 20_000;
    private long balanceCacheMillis = 3_000L;
}

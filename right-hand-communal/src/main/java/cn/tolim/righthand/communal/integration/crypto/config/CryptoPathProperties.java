package cn.tolim.righthand.communal.integration.crypto.config;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "right-hand.api-crypto.path")
public class CryptoPathProperties {

    private List<String> includePatterns = new ArrayList<>(List.of("/api/**", "/auth/**"));

    private List<String> excludePatterns = new ArrayList<>(List.of(
            "/auth/brainid/**",
            "/auth/crypto/public-key",
            "/auth/logout",
            "/api/callback/**",
            "/api/media/callback/**",
            "/api/user/oss/**",
            "/api/user/task/stream/**",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/druid/**",
            "/profile/**"));
}

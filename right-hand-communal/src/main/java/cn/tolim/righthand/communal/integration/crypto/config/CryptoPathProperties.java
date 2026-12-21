package cn.tolim.righthand.communal.integration.crypto.config;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "right-hand.api-crypto.path")
public class CryptoPathProperties {

    private List<String> includePatterns = new ArrayList<>(List.of(
            API_PATH + "/user/**",
            API_PATH + "/public/**",
            API_PATH + "/media/**",
            API_PATH + "/callback/**",
            API_PATH + "/auth/**"));

    private List<String> excludePatterns = new ArrayList<>(List.of(
            API_PATH + "/auth/brainid/**",
            API_PATH + "/auth/crypto/public-key",
            API_PATH + "/auth/logout",
            API_PATH + "/callback/**",
            API_PATH + "/media/callback/**",
            API_PATH + "/user/oss/**",
            API_PATH + "/user/task/stream/**",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html",
            "/druid/**",
            "/profile/**"));
}

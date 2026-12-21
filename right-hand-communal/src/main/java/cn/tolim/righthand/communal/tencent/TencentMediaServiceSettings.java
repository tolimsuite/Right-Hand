package cn.tolim.righthand.communal.tencent;

import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TencentMediaServiceSettings {
    public static final Set<String> SERVICES = Set.of("portrait", "voice", "subtitle");
    private final ConfigService configService;

    public Map<String, String> read(String service) {
        if (!SERVICES.contains(service))
            throw new IllegalArgumentException(Messages.get("error.communal.tencent.tencent_media_service_settings.1"));
        try {
            Map<String, String> values = configService.getConfigValues("tencent_media_" + service);
            return values == null ? Map.of() : values;
        } catch (RuntimeException ex) {
            return Map.of();
        }
    }

    public boolean enabled(String service) {
        return Boolean.parseBoolean(read(service).getOrDefault("enabled", "true"));
    }
}

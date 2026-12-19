package cn.tolim.righthand.communal.integration.core.service;

import cn.tolim.righthand.communal.utils.RealtimeOrigins;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class RealtimeOriginSettings {
    private final ConfigService config;
    private volatile Snapshot snapshot;
    private final Set<String> registeredDefaults = new java.util.concurrent.CopyOnWriteArraySet<>();

    private record Snapshot(String value, long loadedAt) {}

    public RealtimeOriginSettings(ConfigService config) {
        this.config = config;
    }

    public void registerDefault(String value) {
        registeredDefaults.addAll(RealtimeOrigins.parse(value));
    }

    public Set<String> editorOrigins(String fallback) {
        registerDefault(fallback);
        return allowedOrigins(String.join("\n", registeredDefaults));
    }

    public Set<String> allowedOrigins(String environmentDefault) {
        Snapshot current = snapshot;
        long now = System.nanoTime();
        if (current == null || now - current.loadedAt() >= 5_000_000_000L) {
            synchronized (this) {
                current = snapshot;
                if (current == null || now - current.loadedAt() >= 5_000_000_000L) {
                    String value = config.getConfigValue("realtime", "allowed_origins");
                    if (value != null) RealtimeOrigins.parse(value);
                    current = new Snapshot(value, System.nanoTime());
                    snapshot = current;
                }
            }
        }
        return Set.copyOf(RealtimeOrigins.parse(current.value() == null ? environmentDefault : current.value()));
    }
}

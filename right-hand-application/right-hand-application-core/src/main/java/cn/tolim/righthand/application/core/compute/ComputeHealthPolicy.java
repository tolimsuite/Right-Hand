package cn.tolim.righthand.application.core.compute;

import cn.tolim.righthand.core.service.ISysConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ComputeHealthPolicy {
    @Autowired(required = false)
    private ISysConfigService configs;

    private String read(String key) {
        return configs == null ? "" : configs.selectConfigByKey(key);
    }

    public boolean enabled() {
        String v = read("right-hand.compute.health.enabled");
        return v == null || v.isBlank() || "true".equals(v);
    }

    private long seconds(String key, long fallback, long min, long max) {
        String value = read(key);
        if (value == null || value.isBlank()) return fallback;
        try {
            long parsed = Long.parseLong(value);
            if (parsed >= min && parsed <= max) return parsed;
        } catch (NumberFormatException ignored) {
        }
        throw new ServiceException(Messages.get("error.application_core.compute.compute_health_policy.1"), 400);
    }

    public long intervalMillis() {
        return seconds("right-hand.compute.health.intervalSeconds", 20, 10, 300) * 1000;
    }

    public long freshnessMillis() {
        return Math.max(
                intervalMillis() * 2, seconds("right-hand.compute.health.freshnessSeconds", 60, 30, 900) * 1000);
    }

    public boolean reconciliationEnabled() {
        String v = read("right-hand.compute.reconciliation.enabled");
        return v == null || v.isBlank() || "true".equals(v);
    }

    public long reconciliationIntervalMillis() {
        return seconds("right-hand.compute.reconciliation.intervalSeconds", 30, 10, 3600) * 1000;
    }
}

package cn.tolim.righthand.application.core.runtime.tool;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Data
public class RuntimeToolAvailabilityContext {
    private Long runId;
    private Long userId;
    private String moduleCode;
    private Long projectId;
    private Long workspaceId;
    private String contextManifestJson;
    private Object targetRefs;
    private String requiredToolCode;
    private boolean budgetDiscovery;
    private boolean metadataDiscovery;
    private java.util.List<String> candidateModelCodes;

    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private transient Map<Object, Object> discoverySnapshots;

    public synchronized <T> T withDiscoverySnapshot(Supplier<T> discovery) {
        if (discoverySnapshots != null) return discovery.get();
        discoverySnapshots = new HashMap<>();
        try {
            return discovery.get();
        } finally {
            discoverySnapshots = null;
        }
    }

    @SuppressWarnings("unchecked")
    public synchronized <T> T discoveryValue(Object key, Supplier<T> loader) {
        if (discoverySnapshots == null) return loader.get();
        return (T) discoverySnapshots.computeIfAbsent(key, ignored -> loader.get());
    }
}

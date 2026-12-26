package cn.tolim.righthand.application.core.heart;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HeartRegistrySyncService {
    static final String CONFIG_CATEGORY = "heart_registry_sync";
    static final String CONFIG_NAME = "last_snapshot";

    private final HeartModelRouteService routes;
    private final IRightHandAiModelService models;
    private final IRightHandConfigService configs;
    private final ObjectMapper objectMapper;

    public HeartRegistrySyncStatus status() {
        HeartRouteCatalog catalog = routes.currentCatalog();
        Snapshot snapshot = readSnapshot();
        HeartRegistryRevisionDelta delta = null;
        if (snapshot != null && snapshot.lastRevision() != null) {
            try {
                delta = routes.registryRevisionDelta(snapshot.lastRevision());
            } catch (RuntimeException ignored) {
                delta = null;
            }
        }
        return evaluate(catalog, snapshot, delta);
    }

    public HeartRegistrySyncStatus confirm() {
        HeartRouteCatalog catalog = routes.currentCatalog();
        Integer currentRevision = catalog.getRegistryRevision();
        try {
            HeartRegistryRevisionDelta latest = routes.registryRevisionDelta(0);
            if (latest != null) {
                currentRevision = latest.currentRevision();
                catalog.setRegistryRevision(currentRevision);
            }
        } catch (RuntimeException ignored) {
            // Older Heart builds do not expose integer revisions; the version-only baseline remains usable.
        }
        Snapshot snapshot = new Snapshot(
                catalog.getVersion(),
                catalog.getUpdatedAt(),
                Instant.now().toString(),
                currentRevision,
                digestByRoute(catalog));
        try {
            configs.upsertConfigValue(CONFIG_CATEGORY, CONFIG_NAME, objectMapper.writeValueAsString(snapshot));
        } catch (JsonProcessingException invalid) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_registry_sync_service.2"));
        }
        return evaluate(catalog, snapshot, null);
    }

    private Snapshot readSnapshot() {
        String raw = configs.getConfigValue(CONFIG_CATEGORY, CONFIG_NAME);
        if (StringUtils.isBlank(raw)) return null;
        try {
            Snapshot snapshot = objectMapper.readValue(raw, Snapshot.class);
            if (snapshot == null || StringUtils.isBlank(snapshot.version())) {
                throw new ServiceException(Messages.get("error.application_core.heart.heart_registry_sync_service.1"));
            }
            return snapshot;
        } catch (JsonProcessingException invalid) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_registry_sync_service.1"));
        }
    }

    private Map<String, String> digestByRoute(HeartRouteCatalog catalog) {
        Map<String, String> digests = new LinkedHashMap<>();
        for (HeartRouteView view : catalog.getModels()) {
            String key = normalize(view.getRouteKey());
            if (!key.isEmpty() && !digests.containsKey(key)) digests.put(key, digest(view));
        }
        return digests;
    }

    private HeartRegistrySyncStatus evaluate(
            HeartRouteCatalog catalog, Snapshot snapshot, HeartRegistryRevisionDelta delta) {
        Map<String, HeartRouteView> current = new LinkedHashMap<>();
        for (HeartRouteView view : catalog.getModels()) {
            String key = normalize(view.getRouteKey());
            if (!key.isEmpty() && !current.containsKey(key)) current.put(key, view);
        }
        List<RightHandAiModel> bound = boundModels();
        Map<String, List<RightHandAiModel>> boundByRoute = new LinkedHashMap<>();
        List<RemovedBinding> removedBindings = new ArrayList<>();
        for (RightHandAiModel model : bound) {
            String key = normalize(model.getHeartRouteKey());
            boundByRoute.computeIfAbsent(key, ignored -> new ArrayList<>()).add(model);
            if (!current.containsKey(key)) {
                removedBindings.add(new RemovedBinding(
                        model.getId(), model.getModelCode(), model.getModelName(), model.getHeartRouteKey()));
            }
        }
        removedBindings.sort(Comparator.comparing(RemovedBinding::modelId, Comparator.nullsLast(Long::compareTo)));
        int unboundCount = (int) current.keySet().stream()
                .filter(key -> !boundByRoute.containsKey(key))
                .count();

        List<RouteRef> added = new ArrayList<>();
        List<RouteRef> removed = new ArrayList<>();
        List<ChangedRoute> changed = new ArrayList<>();
        if (snapshot != null) {
            Map<String, String> previous = snapshot.routeDigests() == null ? Map.of() : snapshot.routeDigests();
            if (delta != null && snapshot.lastRevision() != null) {
                Map<String, String> changedKeys = new LinkedHashMap<>();
                for (HeartRegistryRevisionDelta.Change change : delta.changes()) {
                    String key = normalize(change.routeKey());
                    if (!key.isEmpty()) changedKeys.put(key, change.changeType());
                }
                for (Map.Entry<String, String> entry : changedKeys.entrySet()) {
                    String key = entry.getKey();
                    HeartRouteView view = current.get(key);
                    String previousDigest = previous.get(key);
                    if (view == null) {
                        if (previousDigest != null) removed.add(new RouteRef(key, null, null, null));
                    } else if (previousDigest == null) {
                        added.add(routeRef(view));
                    } else if (!Objects.equals(previousDigest, digest(view))) {
                        changed.add(changedRoute(key, view, boundByRoute));
                    }
                }
                for (String key : new LinkedHashSet<>(previous.keySet())) {
                    String normalized = normalize(key);
                    if (!current.containsKey(normalized) && !changedKeys.containsKey(normalized)) {
                        removed.add(new RouteRef(normalized, null, null, null));
                    }
                }
            } else {
                for (Map.Entry<String, HeartRouteView> entry : current.entrySet()) {
                    String previousDigest = previous.get(entry.getKey());
                    if (previousDigest == null) {
                        added.add(routeRef(entry.getValue()));
                        continue;
                    }
                    if (!Objects.equals(previousDigest, digest(entry.getValue()))) {
                        changed.add(changedRoute(entry.getKey(), entry.getValue(), boundByRoute));
                    }
                }
                for (String key : new LinkedHashSet<>(previous.keySet())) {
                    if (!current.containsKey(normalize(key))) {
                        removed.add(new RouteRef(normalize(key), null, null, null));
                    }
                }
            }
        }
        added.sort(Comparator.comparing(RouteRef::routeKey));
        changed.sort(Comparator.comparing(ChangedRoute::routeKey));
        removed.sort(Comparator.comparing(RouteRef::routeKey));

        String lastSyncedVersion = snapshot == null ? null : snapshot.version();
        boolean versionMatches = snapshot != null
                && Objects.equals(
                        StringUtils.trimToEmpty(snapshot.version()), StringUtils.trimToEmpty(catalog.getVersion()));
        Integer heartRevision =
                delta != null ? Integer.valueOf(delta.currentRevision()) : catalog.getRegistryRevision();
        Integer lastSyncedRevision = snapshot == null ? null : snapshot.lastRevision();
        boolean revisionMatches = heartRevision != null
                && lastSyncedRevision != null
                && Objects.equals(heartRevision, lastSyncedRevision);
        String status = snapshot == null
                ? "NEVER_SYNCED"
                : versionMatches && (lastSyncedRevision == null || revisionMatches) ? "SYNCED" : "DIFF";
        DiffCounts counts =
                new DiffCounts(added.size(), changed.size(), removed.size(), unboundCount, removedBindings.size());
        Diffs diffs = new Diffs(List.copyOf(added), List.copyOf(changed), List.copyOf(removed));
        int baselineRouteCount = snapshot == null || snapshot.routeDigests() == null
                ? 0
                : snapshot.routeDigests().size();
        return new HeartRegistrySyncStatus(
                catalog.getVersion(),
                catalog.getUpdatedAt(),
                catalog.getSource(),
                catalog.isDegraded(),
                lastSyncedVersion,
                snapshot == null ? null : snapshot.syncedAt(),
                status,
                versionMatches,
                heartRevision,
                lastSyncedRevision,
                revisionMatches,
                current.size(),
                boundByRoute.size(),
                bound.size(),
                baselineRouteCount,
                counts,
                diffs,
                List.copyOf(removedBindings),
                Instant.now().toString());
    }

    private ChangedRoute changedRoute(
            String routeKey, HeartRouteView view, Map<String, List<RightHandAiModel>> boundByRoute) {
        List<RightHandAiModel> boundModels = boundByRoute.getOrDefault(routeKey, List.of());
        List<Long> modelIds = boundModels.stream()
                .map(RightHandAiModel::getId)
                .filter(Objects::nonNull)
                .toList();
        List<String> modelNames = boundModels.stream()
                .map(RightHandAiModel::getModelName)
                .filter(Objects::nonNull)
                .toList();
        return new ChangedRoute(routeKey, modelIds, modelNames, digest(view));
    }

    private List<RightHandAiModel> boundModels() {
        return models
                .list(Wrappers.<RightHandAiModel>query()
                        .select("id", "model_code", "model_name", "heart_route_key")
                        .eq("del_flag", "0")
                        .isNotNull("heart_route_key")
                        .ne("heart_route_key", ""))
                .stream()
                .filter(model -> StringUtils.isNotBlank(model.getHeartRouteKey()))
                .toList();
    }

    private String digest(HeartRouteView view) {
        try {
            return sha256(objectMapper.writeValueAsString(view));
        } catch (JsonProcessingException invalid) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_registry_sync_service.3"));
        }
    }

    private static RouteRef routeRef(HeartRouteView view) {
        return new RouteRef(
                normalize(view.getRouteKey()), view.getDisplayName(), view.getHarnessProduct(), view.getStatus());
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("SHA-256 unavailable", missing);
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private record Snapshot(
            String version,
            String updatedAt,
            String syncedAt,
            Integer lastRevision,
            Map<String, String> routeDigests) {}

    public record DiffCounts(int added, int changed, int removed, int unbound, int removedBindings) {}

    public record RouteRef(String routeKey, String displayName, String harnessProduct, String status) {}

    public record ChangedRoute(String routeKey, List<Long> modelIds, List<String> modelNames, String currentDigest) {}

    public record RemovedBinding(Long modelId, String modelCode, String modelName, String heartRouteKey) {}

    public record Diffs(List<RouteRef> added, List<ChangedRoute> changed, List<RouteRef> removed) {}

    public record HeartRegistrySyncStatus(
            String heartVersion,
            String heartUpdatedAt,
            String heartSource,
            boolean heartDegraded,
            String lastSyncedVersion,
            String lastSyncedAt,
            String status,
            boolean versionMatches,
            Integer heartRevision,
            Integer lastSyncedRevision,
            boolean revisionMatches,
            int heartRouteCount,
            int boundRouteCount,
            int boundModelCount,
            int baselineRouteCount,
            DiffCounts counts,
            Diffs diffs,
            List<RemovedBinding> removedBindings,
            String computedAt) {}
}

package cn.tolim.righthand.application.core.heart;

import cn.tolim.righthand.application.core.model.definition.ModelCapabilityOverrideService;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import cn.tolim.righthand.application.core.platform.service.support.MediaCapabilityNormalizer;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class HeartModelRouteService {
    private final HeartGatewayHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ModelCapabilityOverrideService capabilityOverrides;
    private static final TypeReference<List<ModelCapabilityDefinition>> DEFINITIONS = new TypeReference<>() {};
    private static final long CATALOG_CACHE_NANOS = TimeUnit.SECONDS.toNanos(5);
    private volatile CachedCatalog cachedCatalog;

    public HeartRouteCatalog listRoutes(String routeKey, String status) {
        HeartRouteCatalog catalog = httpClient.fetchRouteCatalog();
        String key = StringUtils.trimToNull(routeKey);
        String state = StringUtils.trimToNull(status);
        List<HeartRouteView> filtered = catalog.getModels().stream()
                .filter(view -> key == null || equalsIgnoreCase(view.getRouteKey(), key))
                .filter(view -> state == null || equalsIgnoreCase(view.getStatus(), state))
                .toList();
        catalog.setModels(new java.util.ArrayList<>(filtered));
        catalog.setCount(filtered.size());
        return catalog;
    }

    public List<ModelCapabilityDefinition> definitions(String routeKey) {
        return definitionsByRouteKey(List.of(routeKey == null ? "" : routeKey))
                .getOrDefault(normalize(routeKey), List.of());
    }

    public List<ModelCapabilityDefinition> definitionsFresh(String routeKey) {
        HeartRouteCatalog catalog = httpClient.fetchRouteCatalog();
        cachedCatalog = new CachedCatalog(catalog, System.nanoTime() + CATALOG_CACHE_NANOS);
        String key = normalize(routeKey);
        for (HeartRouteView view : catalog.getModels()) {
            if (normalize(view.getRouteKey()).equals(key)) return parseDefinitions(view);
        }
        return List.of();
    }

    public List<HeartRouteView> catalogRoutes() {
        return List.copyOf(definitionsCatalog().getModels());
    }

    public HeartRouteCatalog currentCatalog() {
        HeartRouteCatalog catalog = httpClient.fetchRouteCatalog();
        cachedCatalog = new CachedCatalog(catalog, System.nanoTime() + CATALOG_CACHE_NANOS);
        return catalog;
    }

    public HeartRegistryRevisionDelta registryRevisionDelta(int sinceRevision) {
        return httpClient.fetchRegistryRevisionDelta(sinceRevision);
    }

    public HeartRouteView requireActiveRoute(String routeKey) {
        String key = normalize(routeKey);
        if (key.isEmpty()) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.heart.heart_model_route_service.4"), 409);
        }
        HeartRouteCatalog catalog = currentCatalog();
        for (HeartRouteView view : catalog.getModels()) {
            if (!normalize(view.getRouteKey()).equals(key)) continue;
            if (!"active".equalsIgnoreCase(StringUtils.trimToEmpty(view.getStatus()))) {
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.heart.heart_model_route_service.3", view.getRouteKey()),
                        409);
            }
            return view;
        }
        throw new cn.tolim.righthand.support.exception.ServiceException(
                Messages.get(
                        "error.application_core.heart.heart_model_route_service.2", StringUtils.trimToEmpty(routeKey)),
                409);
    }

    public Map<String, List<ModelCapabilityDefinition>> definitionsByRouteKey(Collection<String> routeKeys) {
        List<String> keys = routeKeys == null
                ? List.of()
                : routeKeys.stream()
                        .map(HeartModelRouteService::normalize)
                        .filter(key -> !key.isEmpty())
                        .distinct()
                        .toList();
        if (keys.isEmpty()) return Map.of();
        HeartRouteCatalog catalog = definitionsCatalog();
        Map<String, List<ModelCapabilityDefinition>> result = new LinkedHashMap<>();
        for (HeartRouteView view : catalog.getModels()) {
            String key = normalize(view.getRouteKey());
            if (!keys.contains(key)) continue;
            result.put(key, parseDefinitions(view));
        }
        capabilityOverrides.applyAll(result);
        return result;
    }

    private List<ModelCapabilityDefinition> parseDefinitions(HeartRouteView view) {
        JsonNode node = view.getCapabilityDefinitions();
        if (node == null || !node.isArray() || node.isEmpty()) return List.of();
        try {
            ObjectMapper reader =
                    objectMapper.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
            List<ModelCapabilityDefinition> definitions = reader.convertValue(node, DEFINITIONS);
            if (definitions == null) return List.of();
            for (ModelCapabilityDefinition definition : definitions) {
                if (definition.getBindings() == null) continue;
                for (ModelProtocolBinding binding : definition.getBindings()) {
                    binding.setCapability(MediaCapabilityNormalizer.normalize(binding.getCapability()));
                    binding.setPresentation(MediaCapabilityNormalizer.normalize(binding.getPresentation()));
                    enrichTextCapabilityLimits(view.getCapabilities(), binding);
                }
            }
            return definitions;
        } catch (IllegalArgumentException invalid) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.application_core.heart.heart_model_route_service.1"), 502);
        }
    }

    /** Heart exposes text token windows on the route capabilities; RightHand budget checks read them on the binding. */
    private static void enrichTextCapabilityLimits(JsonNode routeCapabilities, ModelProtocolBinding binding) {
        if (routeCapabilities == null || !routeCapabilities.isObject()) return;
        Map<String, Object> capability = new LinkedHashMap<>();
        if (binding.getCapability() != null) capability.putAll(binding.getCapability());
        copyPositiveLimit(routeCapabilities, capability, "context_length", "contextWindowTokens");
        copyPositiveLimit(routeCapabilities, capability, "max_input_tokens", "maxInputTokens");
        copyPositiveLimit(routeCapabilities, capability, "max_output_tokens", "maxOutputTokens");
        binding.setCapability(capability);
    }

    private static void copyPositiveLimit(
            JsonNode source, Map<String, Object> target, String sourceName, String targetName) {
        JsonNode value = source.get(sourceName);
        if (value == null || !value.isNumber() || value.asLong() <= 0 || value.asLong() > Integer.MAX_VALUE) return;
        Object existing = target.get(targetName);
        if (existing instanceof Number number && number.longValue() > 0) return;
        target.put(targetName, value.asInt());
    }

    private HeartRouteCatalog definitionsCatalog() {
        long now = System.nanoTime();
        CachedCatalog current = cachedCatalog;
        if (current != null && current.expiresAtNanos() > now) return current.catalog();
        synchronized (this) {
            current = cachedCatalog;
            if (current != null && current.expiresAtNanos() > now) return current.catalog();
            try {
                HeartRouteCatalog catalog = httpClient.fetchRouteCatalog();
                cachedCatalog = new CachedCatalog(catalog, now + CATALOG_CACHE_NANOS);
                return catalog;
            } catch (cn.tolim.righthand.support.exception.ServiceException unavailable) {
                if (current == null) throw unavailable;
                cachedCatalog = new CachedCatalog(current.catalog(), now + CATALOG_CACHE_NANOS);
                log.warn(Messages.get("log.application_core.heart.heart_model_route_service.1"));
                return current.catalog();
            }
        }
    }

    private record CachedCatalog(HeartRouteCatalog catalog, long expiresAtNanos) {}

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean equalsIgnoreCase(String left, String right) {
        return left != null
                && right != null
                && left.trim().toLowerCase(Locale.ROOT).equals(right.trim().toLowerCase(Locale.ROOT));
    }
}

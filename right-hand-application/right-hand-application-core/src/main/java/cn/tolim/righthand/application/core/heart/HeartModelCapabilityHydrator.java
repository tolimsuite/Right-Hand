package cn.tolim.righthand.application.core.heart;

import cn.tolim.righthand.application.core.model.definition.ModelSupportOverview;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HeartModelCapabilityHydrator {
    private final HeartModelRouteService heartModelRoutes;

    public Map<Long, List<ModelCapabilityDefinition>> hydrate(Collection<RightHandAiModel> models) {
        if (models == null || models.isEmpty()) return Map.of();
        List<String> routeKeys = models.stream()
                .map(RightHandAiModel::getHeartRouteKey)
                .filter(key -> key != null && !key.isBlank())
                .toList();
        Map<String, List<ModelCapabilityDefinition>> byRoute = heartModelRoutes.definitionsByRouteKey(routeKeys);
        Map<Long, List<ModelCapabilityDefinition>> result = new LinkedHashMap<>();
        for (RightHandAiModel model : models) {
            List<ModelCapabilityDefinition> definitions =
                    byRoute.getOrDefault(normalize(model.getHeartRouteKey()), List.of());
            model.setStructuredCapabilities(!definitions.isEmpty());
            model.setCapabilities(definitions);
            if (!definitions.isEmpty()) {
                ModelSupportOverview.apply(model, definitions);
                result.put(model.getId(), definitions);
            }
        }
        return result;
    }

    public List<ModelCapabilityDefinition> hydrate(RightHandAiModel model) {
        if (model == null) return List.of();
        hydrate(List.of(model));
        return model.getCapabilities() == null ? List.of() : model.getCapabilities();
    }

    public List<ModelCapabilityDefinition> definitions(RightHandAiModel model) {
        if (model == null
                || model.getHeartRouteKey() == null
                || model.getHeartRouteKey().isBlank()) return List.of();
        return heartModelRoutes.definitions(model.getHeartRouteKey());
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}

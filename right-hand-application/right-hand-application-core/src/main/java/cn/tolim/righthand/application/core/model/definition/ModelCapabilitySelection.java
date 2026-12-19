package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import java.util.List;
import java.util.Objects;

public final class ModelCapabilitySelection {
    private ModelCapabilitySelection() {}

    public static List<ModelCapabilityDefinition> candidates(
            List<ModelCapabilityDefinition> definitions, String requested) {
        boolean explicit = requested != null && !requested.isBlank();
        boolean exact = explicit && definitions.stream().anyMatch(d -> Objects.equals(d.getCode(), requested));
        return definitions.stream()
                .filter(d -> Boolean.TRUE.equals(d.getEnabled()))
                .filter(d -> explicit
                        ? Objects.equals(d.getCode(), requested)
                                || (!exact && Objects.equals(d.getGenerateMode(), requested))
                        : Boolean.TRUE.equals(d.getDefaultCapability()))
                .toList();
    }
}

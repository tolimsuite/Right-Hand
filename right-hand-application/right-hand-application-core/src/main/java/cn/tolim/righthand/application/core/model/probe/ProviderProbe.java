package cn.tolim.righthand.application.core.model.probe;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;

public interface ProviderProbe {

    String protocol();

    default String providerCode() {
        return null;
    }

    default boolean supportsModel(RightHandAiModel model) {
        return true;
    }

    default boolean requiresModel() {
        return false;
    }

    ProbeResult probe(RightHandAiModel model, RightHandAiProvider provider);

    default ProbeResult probeProvider(RightHandAiModel routingModel, RightHandAiProvider provider) {
        return probe(routingModel, provider);
    }
}

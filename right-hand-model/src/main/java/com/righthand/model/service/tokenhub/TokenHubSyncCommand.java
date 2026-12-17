package com.righthand.model.service.tokenhub;

import java.math.BigDecimal;
import java.util.List;

public record TokenHubSyncCommand(
        String modelType,
        String capability,
        boolean enabled,
        BigDecimal unitCost,
        List<String> modelIds) {
    public TokenHubSyncCommand {
        modelType = modelType == null ? TokenHubModelType.Text.name() : modelType;
        unitCost = unitCost == null ? BigDecimal.ZERO : unitCost;
        modelIds = modelIds == null ? List.of() : List.copyOf(modelIds);
    }
}

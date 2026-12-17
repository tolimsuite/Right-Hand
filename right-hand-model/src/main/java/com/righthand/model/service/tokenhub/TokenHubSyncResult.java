package com.righthand.model.service.tokenhub;

import java.util.List;

public record TokenHubSyncResult(
        int scanned,
        int imported,
        int skippedExisting,
        int skippedNotOnline,
        List<String> importedModelIds) {
    public TokenHubSyncResult {
        importedModelIds = List.copyOf(importedModelIds);
    }
}

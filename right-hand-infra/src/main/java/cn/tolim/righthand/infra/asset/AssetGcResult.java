package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;

public record AssetGcResult(int purged, List<AssetGcFailure> failures) {

    public AssetGcResult {
        Validate.range(purged, "purged", 0, Integer.MAX_VALUE);
        failures = List.copyOf(Validate.notNull(failures, "failures"));
    }

    public boolean complete() {
        return failures.isEmpty();
    }
}

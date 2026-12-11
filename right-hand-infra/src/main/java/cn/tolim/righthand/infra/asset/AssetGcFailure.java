package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

public record AssetGcFailure(String assetId, String reason) {

    public AssetGcFailure {
        Validate.notBlank(assetId, "assetId");
        Validate.notBlank(reason, "reason");
    }

    static AssetGcFailure of(Id assetId, RuntimeException exception) {
        String message = exception.getMessage();
        return new AssetGcFailure(assetId.value(),
                message == null || message.isBlank() ? exception.getClass().getSimpleName() : message);
    }
}

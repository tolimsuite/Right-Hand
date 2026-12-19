package cn.tolim.righthand.application.core.model.definition;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import com.alibaba.fastjson2.JSON;
import java.util.List;

public final class ModelMigrationDefinitions {
    private ModelMigrationDefinitions() {}

    public static List<ModelCapabilityDefinition> source(
            RightHandAiModel model, List<ModelCapabilityDefinition> configured) {
        if (configured.isEmpty()) return LegacyModelDefinitionConverter.convert(model);
        var result = JSON.parseArray(JSON.toJSONString(configured), ModelCapabilityDefinition.class);
        for (var definition : result) {
            for (var route : definition.getBindings()) {
                if (route.getBillingMode() == null) route.setBillingMode(model.getBillingMode());
            }
        }
        return result;
    }

    public static String routeCode(Long modelId, String original, boolean merge) {
        return merge ? "model_" + modelId + "_" + SecureUtil.sha256(original).substring(0, 16) : original;
    }
}

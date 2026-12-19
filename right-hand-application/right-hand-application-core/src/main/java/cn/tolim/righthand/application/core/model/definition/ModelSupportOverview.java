package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import com.alibaba.fastjson2.JSON;
import java.util.List;
import java.util.Map;

public final class ModelSupportOverview {
    private ModelSupportOverview() {}

    public static void apply(RightHandAiModel model, List<ModelCapabilityDefinition> definitions) {
        if (definitions == null || definitions.isEmpty()) return;
        Boolean image = null;
        Boolean multiImage = null;
        Boolean firstFrame = null;
        Boolean lastFrame = null;
        ModelCapabilityDefinition primaryDefinition = null;
        ModelProtocolBinding primaryBinding = null;
        for (ModelCapabilityDefinition definition : definitions) {
            if (definition == null || !Boolean.TRUE.equals(definition.getEnabled()) || definition.getBindings() == null)
                continue;
            for (ModelProtocolBinding binding : definition.getBindings()) {
                if (binding == null || !Boolean.TRUE.equals(binding.getEnabled())) continue;
                RightHandAiModel view = new RightHandAiModel();
                ModelInvocationResolver.applyResolvedPresentation(view, definition, binding);
                if (primaryBinding == null
                        || Boolean.TRUE.equals(definition.getDefaultCapability())
                                && !Boolean.TRUE.equals(primaryDefinition.getDefaultCapability())) {
                    primaryDefinition = definition;
                    primaryBinding = binding;
                }
                image = union(image, view.getSupportsImageInput());
                multiImage = union(multiImage, view.getSupportsMultiImageInput());
                firstFrame = union(firstFrame, view.getSupportsFirstFrame());
                lastFrame = union(lastFrame, view.getSupportsLastFrame());
            }
        }
        if (primaryBinding != null) {
            model.setCapabilityJson(JSON.toJSONString(
                    primaryBinding.getCapability() == null ? Map.of() : primaryBinding.getCapability()));
            model.setParamMappingJson(JSON.toJSONString(
                    primaryBinding.getParameterMapping() == null ? Map.of() : primaryBinding.getParameterMapping()));
            ModelInvocationResolver.applyResolvedPresentation(model, primaryDefinition, primaryBinding);
        }
        if (image != null) model.setSupportsImageInput(image);
        if (multiImage != null) model.setSupportsMultiImageInput(multiImage);
        if (firstFrame != null) model.setSupportsFirstFrame(firstFrame);
        if (lastFrame != null) model.setSupportsLastFrame(lastFrame);
    }

    private static Boolean union(Boolean accumulated, Boolean next) {
        if (next == null) return accumulated;
        return Boolean.TRUE.equals(accumulated) || next;
    }
}

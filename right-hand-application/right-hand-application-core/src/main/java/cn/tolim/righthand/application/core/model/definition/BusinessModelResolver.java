package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BusinessModelResolver {
    private final IRightHandAiModelService models;
    private final ModelDefinitionService definitions;
    private final ModelBusinessBindingService bindings;

    public RightHandAiModel resolve(String functionCode, String modelCode, String expectedType) {
        var alias = definitions.alias(modelCode);
        RightHandAiModel model = alias == null
                ? models.getOne(Wrappers.<RightHandAiModel>lambdaQuery()
                        .eq(RightHandAiModel::getModelCode, modelCode)
                        .eq(RightHandAiModel::getDelFlag, "0"))
                : models.getById(alias.getModelId());
        if (model == null || !"0".equals(model.getStatus()) || !"0".equals(model.getDelFlag()))
            throw new ServiceException("模型不可用");
        if (!Objects.equals(expectedType, model.getModelType())) throw new ServiceException("业务模型类型不符");
        String capability = bindings.capability(model.getId(), functionCode, null);
        if (definitions.definitions(model.getId()).isEmpty()) return model;
        String defaults = bindings.forFunction(functionCode).stream()
                .filter(binding -> Objects.equals(binding.getModelId(), model.getId())
                        && Objects.equals(binding.getCapabilityCode(), capability))
                .map(binding -> binding.getDefaultsJson() == null ? "{}" : binding.getDefaultsJson())
                .findFirst()
                .orElse(null);
        RightHandAiModel projected = definitions.project(model, capability, defaults);
        if (projected == null) throw new ServiceException("业务模型能力不可用");
        return projected;
    }
}

package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import lombok.Data;

@Data
public class ModelParameterPreviewRequest {
    @NotNull(message = "{validation.application_core.model.definition.model_parameter_preview_request.1}")
    private ModelCapabilityDefinition definition;

    private Map<String, Object> parameters;
}

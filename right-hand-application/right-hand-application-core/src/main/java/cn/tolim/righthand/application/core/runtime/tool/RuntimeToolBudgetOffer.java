package cn.tolim.righthand.application.core.runtime.tool;

import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RuntimeToolBudgetOffer {
    private List<String> modelCodes = new ArrayList<>();
    private List<String> capabilityCodes = new ArrayList<>();
    private List<String> mediaTypes = new ArrayList<>();
    private List<ModelChoice> modelChoices = new ArrayList<>();

    public RuntimeToolBudgetOffer(List<String> modelCodes, List<String> capabilityCodes, List<String> mediaTypes) {
        this.modelCodes = modelCodes;
        this.capabilityCodes = capabilityCodes;
        this.mediaTypes = mediaTypes;
    }

    public record ModelChoice(
            String modelCode,
            String capabilityCode,
            String generateMode,
            Boolean free,
            List<cn.tolim.righthand.application.core.platform.domain.model.ModelParameter> parameterSchema,
            List<cn.tolim.righthand.application.core.platform.domain.model.ModelParameterRule> parameterRules) {}
}

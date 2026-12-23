package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelParameterStructuredChoicesTest {
    private static ModelCapabilityDefinition definition() {
        ModelParameter area = new ModelParameter();
        area.setName("generate_max_pixels");
        area.setType("number");
        area.setChoices(List.of(Map.of("value", 2359296, "label", "1K"), Map.of("value", 4194304, "label", "2K")));
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setParameters(List.of(area));
        return definition;
    }

    @Test
    void structuredChoiceLabelsStillValidateTheirWireValues() {
        assertDoesNotThrow(() ->
                ModelParameterValidator.validateSuppliedValues(definition(), Map.of("generate_max_pixels", 4194304)));
        assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.validateSuppliedValues(
                        definition(), Map.of("generate_max_pixels", 1048576)));
    }
}

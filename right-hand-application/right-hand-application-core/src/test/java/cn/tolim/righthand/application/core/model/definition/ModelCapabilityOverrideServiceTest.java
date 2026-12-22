package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameterRule;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ModelCapabilityOverrideServiceTest {
    private static final String ROUTE = "tencent:minimax-image-h3-highspeed";
    private static final String CODE = "wand_minimax_image_generation";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final IRightHandConfigService configService = mock(IRightHandConfigService.class);
    private ModelCapabilityOverrideService service;

    @BeforeEach
    void setUp() {
        service = new ModelCapabilityOverrideService(configService, objectMapper);
    }

    @Test
    void prepareDerivesOnlyLocalParameterRuleAndPresentationOverrides() throws Exception {
        List<ModelCapabilityDefinition> raw = List.of(rawDefinition());
        List<ModelCapabilityDefinition> submitted = copy(raw);
        ModelCapabilityDefinition changed = submitted.get(0);
        ModelParameter n = parameter(changed, "n");
        n.setType("integer");
        n.setMinimum(new BigDecimal("1"));
        n.setMaximum(new BigDecimal("10"));
        n.setStep(BigDecimal.ONE);
        n.setDefaultValue(1);
        parameter(changed, "area").setDefaultValue("4K");
        changed.setRules(new ArrayList<>(List.of(forbiddenSizeRule())));
        changed.getPresentation().put("maxOutputCount", 10);

        ModelCapabilityOverrideService.PreparedOverride prepared =
                service.prepare("TENCENT:MINIMAX-IMAGE-H3-HIGHSPEED", raw, submitted);

        assertFalse(prepared.empty());
        assertEquals(ROUTE, prepared.routeKey());
        JsonNode document = objectMapper.readTree(prepared.json());
        JsonNode capability = document.path("capabilities").path(CODE);
        assertTrue(capability.path("parameters").has("n"));
        assertTrue(capability.path("parameters").has("area"));
        assertFalse(capability.path("parameters").has("prompt"));
        assertEquals(1, capability.path("rules").size());
        assertEquals(10, capability.path("presentation").path("maxOutputCount").asInt());
        assertFalse(capability.path("presentation").has("supportsTextInput"));
        assertFalse(prepared.json().contains("bindings"));

        service.store(prepared);
        verify(configService).upsertConfigValue(ModelCapabilityOverrideService.CONFIG_CATEGORY, ROUTE, prepared.json());

        RightHandConfig row = new RightHandConfig();
        row.setConfigName(ROUTE);
        row.setConfigValue(prepared.json());
        when(configService.list(org.mockito.ArgumentMatchers.<Wrapper<RightHandConfig>>any()))
                .thenReturn(List.of(row));
        List<ModelCapabilityDefinition> effective = copy(raw);
        service.applyAll(Map.of(ROUTE, effective));

        ModelParameter appliedN = parameter(effective.get(0), "n");
        assertEquals("integer", appliedN.getType());
        assertEquals(0, appliedN.getMinimum().compareTo(BigDecimal.ONE));
        assertEquals(0, appliedN.getMaximum().compareTo(BigDecimal.TEN));
        assertEquals(1, appliedN.getDefaultValue());
        assertEquals("4K", parameter(effective.get(0), "area").getDefaultValue());
        assertEquals(1, effective.get(0).getRules().size());
        assertEquals(10, effective.get(0).getPresentation().get("maxOutputCount"));
        assertEquals(true, effective.get(0).getPresentation().get("supportsTextInput"));
        assertEquals("tokenhub-image", effective.get(0).getBindings().get(0).getProtocol());
    }

    @Test
    void prepareRejectsHeartOwnedOrNonEditableShapeChanges() throws Exception {
        List<ModelCapabilityDefinition> raw = List.of(rawDefinition());

        List<ModelCapabilityDefinition> changedCode = copy(raw);
        changedCode.get(0).setCode("changed");
        ServiceException codeFailure =
                assertThrows(ServiceException.class, () -> service.prepare(ROUTE, raw, changedCode));
        assertTrue(codeFailure.getMessage().contains("由 Heart 模型注册表维护"));

        List<ModelCapabilityDefinition> changedBinding = copy(raw);
        changedBinding.get(0).getBindings().get(0).setProtocol("changed-protocol");
        ServiceException bindingFailure =
                assertThrows(ServiceException.class, () -> service.prepare(ROUTE, raw, changedBinding));
        assertTrue(bindingFailure.getMessage().contains("由 Heart 模型注册表维护"));

        List<ModelCapabilityDefinition> removedParameter = copy(raw);
        changedParameter(removedParameter);
        ServiceException parameterFailure =
                assertThrows(ServiceException.class, () -> service.prepare(ROUTE, raw, removedParameter));
        assertTrue(parameterFailure.getMessage().contains("不能新增、删除或重命名参数"));
    }

    @Test
    void replacingWithHeartValuesClearsTheStoredOverride() throws Exception {
        List<ModelCapabilityDefinition> raw = List.of(rawDefinition());
        ModelCapabilityOverrideService.PreparedOverride empty = service.prepare(ROUTE, raw, copy(raw));
        assertTrue(empty.empty());
        assertEquals("{}", empty.json());

        when(configService.getConfigValue(ModelCapabilityOverrideService.CONFIG_CATEGORY, ROUTE))
                .thenReturn(null);
        service.store(empty);
        verify(configService, never()).upsertConfigValue(any(), any(), any());

        when(configService.getConfigValue(ModelCapabilityOverrideService.CONFIG_CATEGORY, ROUTE))
                .thenReturn("{\"capabilities\":{\"" + CODE + "\":{}}}");
        service.store(empty);
        verify(configService).upsertConfigValue(ModelCapabilityOverrideService.CONFIG_CATEGORY, ROUTE, "{}");
    }

    private static void changedParameter(List<ModelCapabilityDefinition> definitions) {
        definitions.get(0).getParameters().removeIf(item -> "area".equals(item.getName()));
    }

    private List<ModelCapabilityDefinition> copy(List<ModelCapabilityDefinition> source) throws Exception {
        return objectMapper.readValue(
                objectMapper.writeValueAsString(source), new TypeReference<List<ModelCapabilityDefinition>>() {});
    }

    private static ModelCapabilityDefinition rawDefinition() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setCode(CODE);
        definition.setLabel("Image API: wand/minimax-image/generation");
        definition.setGenerateMode("text_to_image");
        definition.setEnabled(true);
        definition.setDefaultCapability(true);
        definition.setParameters(new ArrayList<>(List.of(
                field("prompt", "string"),
                field("n", "number"),
                field("size", "string"),
                field("area", "string"),
                field("output_format", "string"),
                field("output_compression", "number"))));
        definition.setRules(new ArrayList<>());
        definition.setPresentation(new LinkedHashMap<>(Map.of("supportsTextInput", true, "maxOutputCount", 1)));
        ModelProtocolBinding binding = new ModelProtocolBinding();
        binding.setCode("official");
        binding.setProtocol("tokenhub-image");
        binding.setDefaultBinding(true);
        binding.setEnabled(true);
        binding.setApiSuffix("/wand/minimax-image/generation");
        binding.setParameterMapping(new LinkedHashMap<>(Map.of("n", "n")));
        definition.setBindings(new ArrayList<>(List.of(binding)));
        return definition;
    }

    private static ModelParameter field(String name, String type) {
        ModelParameter field = new ModelParameter();
        field.setName(name);
        field.setLabel(name);
        field.setType(type);
        if ("area".equals(name)) field.setChoices(List.of("1K", "2K", "4K"));
        return field;
    }

    private static ModelParameter parameter(ModelCapabilityDefinition definition, String name) {
        return definition.getParameters().stream()
                .filter(item -> name.equals(item.getName()))
                .findFirst()
                .orElseThrow();
    }

    private static ModelParameterRule forbiddenSizeRule() {
        ModelParameterRule rule = new ModelParameterRule();
        rule.setLabel("size 为具体 WxH 时禁用 aspect_ratio 与 area");
        rule.setMatch("all");
        ModelParameterRule.Condition present = new ModelParameterRule.Condition();
        present.setField("size");
        present.setOperator("present");
        ModelParameterRule.Condition notAuto = new ModelParameterRule.Condition();
        notAuto.setField("size");
        notAuto.setOperator("neq");
        notAuto.setValue("auto");
        rule.setConditions(List.of(present, notAuto));
        ModelParameterRule.Action action = new ModelParameterRule.Action();
        action.setField("area");
        action.setOperator("forbidden");
        rule.setActions(List.of(action));
        return rule;
    }
}

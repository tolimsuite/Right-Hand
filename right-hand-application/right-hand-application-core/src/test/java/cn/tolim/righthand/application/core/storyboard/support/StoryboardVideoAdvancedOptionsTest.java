package cn.tolim.righthand.application.core.storyboard.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateRequest;
import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StoryboardVideoAdvancedOptionsTest {

    private static ModelParameter param(String name, String type, ModelParameter... properties) {
        ModelParameter parameter = new ModelParameter();
        parameter.setName(name);
        parameter.setType(type);
        parameter.setProperties(properties.length == 0 ? null : List.of(properties));
        return parameter;
    }

    private static AiModelConfigVo config() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setParameters(List.of(
                param("prompt", "string"),
                param("duration", "number"),
                param("resolution", "string"),
                param("seed", "number"),
                param("settings", "object", param("resolution", "string"), param("audio", "string")),
                param("options", "object", param("watermark_info", "object", param("enabled", "boolean")))));
        AiModelConfigVo config = new AiModelConfigVo();
        config.setResolvedDefinition(definition);
        return config;
    }

    @Test
    void forwardsSchemaDeclaredExtensionFieldsAndLetsCoreKeepMappedFields() {
        StoryboardVideoGenerateRequest request = new StoryboardVideoGenerateRequest();
        request.setModelParameters(new LinkedHashMap<>(Map.of(
                "prompt",
                "ignored duplicate",
                "duration",
                99,
                "aspect_ratio",
                "9:16",
                "resolution",
                "1080p",
                "seed",
                42,
                "settings",
                new LinkedHashMap<>(Map.of("resolution", "1080p", "audio", "native")),
                "options",
                new LinkedHashMap<>(Map.of("watermark_info", new LinkedHashMap<>(Map.of("enabled", false)))))));
        Map<String, Object> merged =
                StoryboardVideoAdvancedOptions.merge(Map.of("existing", "kept"), request, config());
        assertEquals("kept", merged.get("existing"));
        assertEquals(42, merged.get("seed"));
        assertEquals(Map.of("resolution", "1080p", "audio", "native"), merged.get("settings"));
        assertEquals(Map.of("watermark_info", Map.of("enabled", false)), merged.get("options"));
        assertFalse(merged.containsKey("prompt"));
        assertFalse(merged.containsKey("duration"));
        assertFalse(merged.containsKey("resolution"));
        assertTrue(merged.containsKey("seed"));
    }

    @Test
    void rejectsUnknownExtensionFieldsInsteadOfSilentlyPassingThem() {
        StoryboardVideoGenerateRequest request = new StoryboardVideoGenerateRequest();
        request.setModelParameters(Map.of("not_declared", "value"));
        ServiceException failure = assertThrows(
                ServiceException.class, () -> StoryboardVideoAdvancedOptions.merge(Map.of(), request, config()));
        assertTrue(failure.getMessage().contains("not_declared"));
    }

    @Test
    void noModelParametersKeepsExistingProviderOptionsUnchanged() {
        Map<String, Object> planned = new LinkedHashMap<>(Map.of("output_format", "mp4"));
        StoryboardVideoGenerateRequest request = new StoryboardVideoGenerateRequest();
        Map<String, Object> merged = StoryboardVideoAdvancedOptions.merge(planned, request, config());
        assertEquals(Map.of("output_format", "mp4"), merged);
    }

    @Test
    void snapshotReadRestoreRoundTripsRawModelParametersWithTypesAndNestedShape() throws Exception {
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("resolution", "1080p");
        nested.put("audio", "native");
        nested.put("steps", new ArrayList<>(List.of(1, 2, 3)));
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("watermark_info", new LinkedHashMap<>(Map.of("enabled", false)));
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("duration", 99);
        raw.put("seed", 42);
        raw.put("settings", nested);
        raw.put("options", options);
        raw.put("not_submitted", null);

        Map<String, Object> snap = StoryboardVideoAdvancedOptions.snapshot(
                Map.of("omni_reference_task_type", "reference", "output_format", "mp4"), raw);
        assertEquals("reference", snap.get("omni_reference_task_type"));
        assertEquals("mp4", snap.get("output_format"));
        Map<String, Object> snapParams = (Map<String, Object>) snap.get("modelParameters");
        assertEquals(42, snapParams.get("seed"));
        assertFalse(snapParams.containsKey("duration"));
        assertFalse(snapParams.containsKey("not_submitted"));

        ObjectMapper mapper = new ObjectMapper();
        JsonNode shot = mapper.valueToTree(Map.of("videoOptions", snap));
        Map<String, Object> read = StoryboardVideoAdvancedOptions.read(shot);
        StoryboardVideoGenerateRequest restored = new StoryboardVideoGenerateRequest();
        StoryboardVideoAdvancedOptions.restore(restored, read);
        assertEquals("reference", restored.getOmniReferenceTaskType());
        assertEquals("mp4", restored.getOutputFormat());
        assertEquals(42, restored.getModelParameters().get("seed"));
        assertEquals("1080p", ((Map<?, ?>) restored.getModelParameters().get("settings")).get("resolution"));
        assertEquals(
                false,
                ((Map<?, ?>) ((Map<?, ?>) restored.getModelParameters().get("options")).get("watermark_info"))
                        .get("enabled"));
        assertEquals(
                List.of(1, 2, 3), ((Map<?, ?>) restored.getModelParameters().get("settings")).get("steps"));
    }

    @Test
    void oldSnapshotWithoutModelParametersStillRestoresAndLeavesParametersUnset() throws Exception {
        JsonNode shot = new ObjectMapper()
                .readTree("{\"videoOptions\":{\"omni_reference_task_type\":\"reference\",\"output_format\":\"mp4\"}}");
        StoryboardVideoGenerateRequest request = new StoryboardVideoGenerateRequest();
        StoryboardVideoAdvancedOptions.restore(request, StoryboardVideoAdvancedOptions.read(shot));
        assertEquals("reference", request.getOmniReferenceTaskType());
        assertEquals("mp4", request.getOutputFormat());
        assertEquals(null, request.getModelParameters());
    }

    @Test
    void corruptOrUnknownSnapshotShapeFailsInsteadOfSilentlyDropping() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        assertThrows(
                ServiceException.class,
                () -> StoryboardVideoAdvancedOptions.read(
                        mapper.readTree("{\"videoOptions\":{\"modelParameters\":\"not-an-object\"}}")));
        assertThrows(
                ServiceException.class,
                () -> StoryboardVideoAdvancedOptions.read(mapper.readTree("{\"videoOptions\":{\"unexpected\":true}}")));
        assertThrows(
                ServiceException.class,
                () -> StoryboardVideoAdvancedOptions.read(mapper.readTree("{\"videoOptions\":[]}")));
    }
}

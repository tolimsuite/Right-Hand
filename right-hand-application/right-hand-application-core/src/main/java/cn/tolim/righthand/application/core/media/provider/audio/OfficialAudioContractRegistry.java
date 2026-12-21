package cn.tolim.righthand.application.core.media.provider.audio;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.heart.HeartRouteView;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.dialect.Dialects;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public final class OfficialAudioContractRegistry {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final SchemaRegistry SCHEMAS = SchemaRegistry.withDialects(
            List.of(Dialects.getDraft202012()),
            builder -> builder.defaultDialectId("https://json-schema.org/draft/2020-12/schema")
                    .schemaRegistryConfig(SchemaRegistryConfig.builder()
                            .typeLoose(false)
                            .losslessNarrowing(false)
                            .build())
                    .schemaLoader(loader -> loader.fetchRemoteResources(false)
                            .resourceLoaders(loaders -> loaders.values(List::clear))));
    private final JsonNode contracts;
    private final HeartModelRouteService heartRoutes;
    private final Map<String, Schema> compiled = new ConcurrentHashMap<>();

    public OfficialAudioContractRegistry(HeartModelRouteService heartRoutes) {
        this.heartRoutes = heartRoutes;
        try (var stream = new ClassPathResource("provider/audio/official-audio-contracts.json").getInputStream()) {
            contracts = JSON.readTree(stream);
        } catch (Exception ex) {
            throw new IllegalStateException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.1"), ex);
        }
    }

    public JsonNode contract(String code) {
        JsonNode result = code == null ? null : contracts.get(code);
        if (result == null || !result.isObject())
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.2"));
        return result.deepCopy();
    }

    public List<Map<String, Object>> catalog(String vendor) {
        List<Map<String, Object>> result = new ArrayList<>();
        Set<String> enabledOperations = new java.util.HashSet<>();
        for (JsonNode model : allTemplates())
            for (JsonNode capability : model.path("capabilities"))
                for (JsonNode binding : capability.path("bindings"))
                    enabledOperations.add(binding.path("capability")
                            .path("officialAudioOperation")
                            .asText());
        contracts.fields().forEachRemaining(entry -> {
            if (enabledOperations.contains(entry.getKey())
                    && (vendor == null
                            || vendor.equals(entry.getValue().path("vendor").asText()))) {
                Map<String, Object> item = JSON.convertValue(entry.getValue(), LinkedHashMap.class);
                item.remove("parameters");
                item.put("code", entry.getKey());
                result.add(item);
            }
        });
        return result;
    }

    public JsonNode template(String model) {
        for (JsonNode item : allTemplates())
            if (item.path("realModelCode").asText().equals(model)) return item.deepCopy();
        throw new ServiceException(
                Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.3"));
    }

    private List<JsonNode> allTemplates() {
        List<JsonNode> result = new ArrayList<>();
        for (HeartRouteView view : heartRoutes.catalogRoutes()) {
            if (!"audio".equalsIgnoreCase(view.getModality())) continue;
            JsonNode definitions = view.getCapabilityDefinitions();
            if (definitions == null || !definitions.isArray() || definitions.isEmpty()) continue;
            ObjectNode template = JSON.createObjectNode();
            String modelCode = view.getModelName();
            template.put("vendor", view.getVendor());
            template.put("modelCode", modelCode);
            template.put("realModelCode", modelCode);
            template.put("modelName", view.getDisplayName() == null ? modelCode : view.getDisplayName());
            template.put("modelType", "audio");
            template.put("status", view.getStatus());
            if (view.getSourceUrls() != null)
                template.set("sourceUrls", view.getSourceUrls().deepCopy());
            template.set("capabilities", definitions.deepCopy());
            result.add(template);
        }
        return result;
    }

    public static String operation(AiModelConfigVo config) {
        try {
            JsonNode capability = JSON.readTree(config.getCapabilityJson());
            String value = capability.path("officialAudioOperation").asText("");
            if (!value.isBlank()) return value;
        } catch (Exception ignored) {
        }
        if ("minimax-music".equalsIgnoreCase(config.getProtocol())) return "minimax.post.music_generation";
        throw new ServiceException(
                Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.4"));
    }

    public Plan prepare(String vendor, AiModelConfigVo config, MediaAudioGenerateRequest request) {
        String code = operation(config);
        JsonNode contract = contract(code);
        if (!vendor.equals(contract.path("vendor").asText()))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.5"));
        Map<String, Object> values = request.getOptions() == null
                ? new LinkedHashMap<>()
                : JSON.convertValue(request.getOptions(), LinkedHashMap.class);
        if ("minimax".equals(vendor)
                && (!hasExplicitOperation(config)
                        || request.getTtsText() != null
                        || values.containsKey("isInstrumental"))) values = legacyMinimax(request, values);
        values = new LinkedHashMap<>(ModelConfiguredRequestBody.apply(config, values, request));
        if ("WS".equals(contract.path("method").asText())) {
            Map<String, Object> query = values.get("queryParameters") instanceof Map<?, ?> q
                    ? JSON.convertValue(q, LinkedHashMap.class)
                    : new LinkedHashMap<>();
            Object selected = query.get("model_id");
            if (selected != null && !config.getRealModelCode().equals(selected))
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.6"));
            query.put("model_id", config.getRealModelCode());
            values.put("queryParameters", query);
        }
        String field = contract.path("modelField").asText("");
        if (!field.isBlank()) {
            Object supplied = values.get(field);
            if (supplied != null && !config.getRealModelCode().equals(supplied))
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.6"));
            if (!SeedAudioArkRequest.VENDOR.equals(vendor)) values.put(field, config.getRealModelCode());
        }
        if (SeedAudioArkRequest.VENDOR.equals(vendor)) {
            JsonNode options = JSON.valueToTree(values);
            SeedAudioArkRequest.validateOptions(options);
            validate(code + ".client", contract.path("clientSchema"), options);
            values = SeedAudioArkRequest.toWire(options);
        }
        validateModel(vendor, contract, config.getRealModelCode());
        if (!Set.of("music-2.6", "music-cover").contains(config.getRealModelCode())) {
            JsonNode profile = template(config.getRealModelCode());
            boolean allowed = false;
            for (JsonNode capability : profile.path("capabilities"))
                for (JsonNode binding : capability.path("bindings"))
                    if (code.equals(binding.path("capability")
                            .path("officialAudioOperation")
                            .asText())) allowed = true;
            if (!allowed)
                throw cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode
                        .MODEL_CAPABILITY_INVALID
                        .reject(Messages.get(
                        "error.application_core.media.provider.audio.official_audio_contract_registry.11"));
        }
        ObjectNode body = JSON.valueToTree(values);
        validate(code, contract.path("requestSchema"), body);
        OfficialAudioConstraints.validate(vendor, code, config, body);
        Map<String, Object> path = removeObject(values, "pathParameters");
        Map<String, Object> query = removeObject(values, "queryParameters");
        return new Plan(
                code,
                vendor,
                contract.path("method").asText(),
                contract.path("contentType").asText(),
                contract.path("resultKind").asText(),
                contract.path("adminOnly").asBoolean(),
                values,
                path,
                query);
    }

    private void validate(String code, JsonNode definition, JsonNode body) {
        Schema schema = compiled.computeIfAbsent(code, ignored -> SCHEMAS.getSchema(definition));
        var failures = schema.validate(body);
        if (!failures.isEmpty()) {
            String locations = failures.stream()
                    .limit(3)
                    .map(error -> error.getInstanceLocation() + " (" + error.getKeyword() + ")")
                    .collect(java.util.stream.Collectors.joining("、"));
            throw cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID
                    .reject(Messages.get(
                    "error.application_core.media.provider.audio.official_audio_contract_registry.12", locations));
        }
    }

    public static boolean hasExplicitOperation(AiModelConfigVo config) {
        try {
            return JSON.readTree(config.getCapabilityJson()).hasNonNull("officialAudioOperation");
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void validateModel(String vendor, JsonNode contract, String model) {
        boolean valid = switch (vendor) {
            case "mureka" -> Set.of("mureka-9.5", "mureka-o2", "mureka-8").contains(model);
            case "seed" -> "seed-audio-1.0".equals(model);
            case SeedAudioArkRequest.VENDOR -> SeedAudioArkRequest.MODEL.equals(model);
            case "minimax" -> Set.of("music-3.0", "music-2.6", "music-cover").contains(model);
            case "elevenlabs" ->
                Set.of("eleven_v4", "eleven_v4_turbo", "music_v2_5").contains(model);
            case "sonilo" -> model != null && !model.isBlank();
            default -> false;
        };
        if (!valid)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.7"));
        String path = contract.path("path").asText();
        if ("mureka-o2".equals(model)
                && (path.contains("instrumental") || path.contains("soundtrack") || path.contains("vocal-clone")))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.8"));
        if ("elevenlabs".equals(vendor) && ("music_v2_5".equals(model) != path.startsWith("/v1/music")))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_contract_registry.9"));
    }

    private static Map<String, Object> legacyMinimax(MediaAudioGenerateRequest request, Map<String, Object> values) {
        for (String[] alias : List.of(
                new String[] {"isInstrumental", "is_instrumental"},
                new String[] {"lyricsOptimizer", "lyrics_optimizer"},
                new String[] {"aigcWatermark", "aigc_watermark"},
                new String[] {"coverFeatureId", "cover_feature_id"},
                new String[] {"audioUrl", "audio_url"})) {
            if (values.containsKey(alias[0])) {
                Object value = values.remove(alias[0]);
                if (values.containsKey(alias[1]) && !java.util.Objects.equals(values.get(alias[1]), value))
                    throw new ServiceException(Messages.get(
                            "error.application_core.media.provider.audio.official_audio_contract_registry.10"));
                values.put(alias[1], value);
            }
        }
        if (!values.containsKey("prompt") && request.getTtsText() != null) values.put("prompt", request.getTtsText());
        for (String optional : List.of("prompt", "lyrics"))
            if (values.get(optional) instanceof String text && text.isBlank()) values.remove(optional);
        Map<String, Object> audio = values.get("audio_setting") instanceof Map<?, ?> existing
                ? JSON.convertValue(existing, LinkedHashMap.class)
                : new LinkedHashMap<>();
        if (request.getAudioFormat() != null) audio.putIfAbsent("format", request.getAudioFormat());
        if (request.getSampleRate() != null) audio.putIfAbsent("sample_rate", request.getSampleRate());
        if (values.containsKey("bitrate")) audio.put("bitrate", values.remove("bitrate"));
        if (!audio.isEmpty()) values.put("audio_setting", audio);
        values.putIfAbsent("output_format", Boolean.TRUE.equals(values.get("stream")) ? "hex" : "url");
        return values;
    }

    private static Map<String, Object> removeObject(Map<String, Object> values, String field) {
        Object result = values.remove(field);
        return result == null ? Map.of() : JSON.convertValue(result, LinkedHashMap.class);
    }

    public record Plan(
            String operation,
            String vendor,
            String method,
            String contentType,
            String resultKind,
            boolean adminOnly,
            Map<String, Object> body,
            Map<String, Object> path,
            Map<String, Object> query) {}
}

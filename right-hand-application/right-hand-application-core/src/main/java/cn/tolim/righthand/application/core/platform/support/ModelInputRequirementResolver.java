package cn.tolim.righthand.application.core.platform.support;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashSet;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ModelInputRequirementResolver {

    public static final String TEXT_ONLY = "text_only";
    public static final String IMAGE_OPTIONAL = "image_optional";
    public static final String IMAGE_REQUIRED = "image_required";
    public static final String VIDEO_REQUIRED = "video_required";
    public static final String BY_CAPABILITY = "by_capability";

    private static final String TYPE_TEXT = "text";
    private static final String TYPE_IMAGE = "image";
    private static final String TYPE_VIDEO = "video";
    private static final String TYPE_AUDIO = "audio";

    private static final String MODE_VIDEO_TO_VIDEO = "video_to_video";
    private static final String MODE_TEXT_TO_IMAGE = "text_to_image";
    private static final String MODE_TEXT_TO_VIDEO = "text_to_video";
    private static final String MODE_REFERENCE_TO_VIDEO = "reference_to_video";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ModelInputRequirementResolver() {}

    public static String resolve(
            String modelType, String generateMode, String capabilityJson, Boolean supportsImageInput) {
        if (StrUtil.equals(TYPE_TEXT, modelType)) {
            return Boolean.TRUE.equals(supportsImageInput) ? IMAGE_OPTIONAL : TEXT_ONLY;
        }
        if (StrUtil.equals(TYPE_AUDIO, modelType)) {
            return TEXT_ONLY;
        }

        CapabilitySignal signal = parseCapability(capabilityJson);

        if (StrUtil.equals(TYPE_IMAGE, modelType)) {
            return resolveImage(generateMode, supportsImageInput, signal);
        }
        if (StrUtil.equals(TYPE_VIDEO, modelType)) {
            return resolveVideo(generateMode, signal);
        }
        return TEXT_ONLY;
    }

    private static String resolveImage(String generateMode, Boolean supportsImageInput, CapabilitySignal signal) {
        if (signal.maxRef != null && signal.maxRef == 0) {
            return TEXT_ONLY;
        }
        if (Boolean.FALSE.equals(supportsImageInput)) {
            return TEXT_ONLY;
        }
        if (signal.minRef != null && signal.minRef >= 1) {
            return IMAGE_REQUIRED;
        }
        boolean hasT2i = signal.scenes.contains("textToImage");
        boolean hasI2i = signal.scenes.contains("imageToImage");
        if (hasT2i && hasI2i) {
            return IMAGE_OPTIONAL;
        }
        if (hasI2i) {
            return IMAGE_REQUIRED;
        }
        if (hasT2i) {
            return TEXT_ONLY;
        }
        if (StrUtil.equals(MODE_TEXT_TO_IMAGE, generateMode)) {
            return Boolean.TRUE.equals(supportsImageInput) ? IMAGE_OPTIONAL : TEXT_ONLY;
        }
        return StrUtil.isBlank(generateMode) ? IMAGE_OPTIONAL : IMAGE_REQUIRED;
    }

    private static String resolveVideo(String generateMode, CapabilitySignal signal) {
        boolean hasVideoScene = signal.scenes.contains("videoToVideo");
        boolean hasTextScene = signal.scenes.contains("textToVideo");
        boolean hasImageScene = signal.scenes.contains("imageToVideo")
                || signal.scenes.contains("startEndToVideo")
                || signal.scenes.contains("referenceToVideo")
                || signal.scenes.contains("multiFrame");
        if (hasVideoScene && (hasTextScene || hasImageScene)) {
            return BY_CAPABILITY;
        }
        if (hasVideoScene || (signal.scenes.isEmpty() && StrUtil.equals(MODE_VIDEO_TO_VIDEO, generateMode))) {
            return VIDEO_REQUIRED;
        }
        if (signal.minRef != null && signal.minRef >= 1) {
            return IMAGE_REQUIRED;
        }
        if (hasTextScene && hasImageScene) {
            return IMAGE_OPTIONAL;
        }
        if (hasImageScene) {
            return IMAGE_REQUIRED;
        }
        if (hasTextScene) {
            return TEXT_ONLY;
        }
        if (StrUtil.equals(MODE_TEXT_TO_VIDEO, generateMode)) {
            return TEXT_ONLY;
        }
        if (signal.scenes.isEmpty()
                && StrUtil.equals(MODE_REFERENCE_TO_VIDEO, generateMode)
                && Integer.valueOf(0).equals(signal.minRef)
                && (signal.supportsReferenceAudio || signal.supportsVideoInput)) {
            return IMAGE_OPTIONAL;
        }
        return StrUtil.isBlank(generateMode) ? IMAGE_OPTIONAL : IMAGE_REQUIRED;
    }

    private static CapabilitySignal parseCapability(String capabilityJson) {
        CapabilitySignal signal = new CapabilitySignal();
        if (StrUtil.isBlank(capabilityJson)) {
            return signal;
        }
        try {
            JsonNode root = MAPPER.readTree(capabilityJson);
            JsonNode sceneRules = root.path("sceneRules");
            if (sceneRules.isObject()) {
                sceneRules.fieldNames().forEachRemaining(signal.scenes::add);
            }
            JsonNode minRefNode = root.path("minReferenceImages");
            if (minRefNode.isInt()) {
                signal.minRef = minRefNode.intValue();
            }
            JsonNode maxRefNode = root.path("maxReferenceImages");
            if (maxRefNode.isInt()) {
                signal.maxRef = maxRefNode.intValue();
            }
            signal.supportsReferenceAudio = root.path("supportsReferenceAudio").asBoolean(false);
            signal.supportsVideoInput = root.path("supportsVideoInput").asBoolean(false);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.platform.support.model_input_requirement_resolver.1", e.getMessage()));
        }
        return signal;
    }

    private static final class CapabilitySignal {
        private final Set<String> scenes = new HashSet<>();
        private Integer minRef;
        private Integer maxRef;
        private boolean supportsReferenceAudio;
        private boolean supportsVideoInput;
    }
}

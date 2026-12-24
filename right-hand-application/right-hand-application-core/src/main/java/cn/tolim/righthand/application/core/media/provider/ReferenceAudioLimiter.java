package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ReferenceAudioLimiter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static final String KEY_SUPPORTS_REFERENCE_AUDIO = "supportsReferenceAudio";

    public static final String KEY_REQUIRES_GENERATED_AUDIO = "referenceAudioRequiresGeneratedAudio";

    public static final String KEY_MAX_REFERENCE_AUDIOS = "maxReferenceAudios";

    public static final String KEY_MIN_DURATION_SECONDS = "referenceAudioMinDurationSeconds";

    public static final String KEY_MAX_DURATION_SECONDS = "referenceAudioMaxDurationSeconds";

    public static final String KEY_MAX_TOTAL_DURATION_SECONDS = "referenceAudioMaxTotalDurationSeconds";

    public static final String KEY_REFERENCE_AUDIO_FORMATS = "referenceAudioFormats";

    public static final String KEY_REQUIRED = "referenceAudioRequired";

    public static final String KEY_MAX_FILE_SIZE_MB = "referenceAudioMaxFileSizeMb";

    private static final List<String> PROBEABLE_FORMATS = List.of("wav", "pcm", "mp3", "m4a", "aac", "adts");

    private ReferenceAudioLimiter() {}

    public static ReferenceAudioCapability readCapability(AiModelConfigVo modelConfig) {
        return readCapabilityJson(Objects.isNull(modelConfig) ? null : modelConfig.getCapabilityJson());
    }

    public static ReferenceAudioCapability readCapabilityJson(String capabilityJson) {
        ReferenceAudioCapability capability = new ReferenceAudioCapability();
        if (StrUtil.isBlank(capabilityJson)) {
            return capability;
        }
        JsonNode node;
        try {
            node = MAPPER.readTree(capabilityJson);
        } catch (Exception ex) {
            log.warn(Messages.get("log.application_core.media.provider.reference_audio_limiter.1", ex.getMessage()));
            return capability;
        }
        if (Objects.isNull(node) || !node.isObject()) {
            return capability;
        }
        capability.supported = node.path(KEY_SUPPORTS_REFERENCE_AUDIO).asBoolean(false);
        capability.required = node.path(KEY_REQUIRED).asBoolean(false);
        capability.generatedAudioRequired = !node.has(KEY_REQUIRES_GENERATED_AUDIO)
                || node.path(KEY_REQUIRES_GENERATED_AUDIO).asBoolean(true);
        capability.maxCount = node.path(KEY_MAX_REFERENCE_AUDIOS).asInt(0);
        capability.minDurationSeconds = decimal(node.path(KEY_MIN_DURATION_SECONDS));
        capability.maxDurationSeconds = decimal(node.path(KEY_MAX_DURATION_SECONDS));
        capability.maxTotalDurationSeconds = decimal(node.path(KEY_MAX_TOTAL_DURATION_SECONDS));
        capability.clipDurationSeconds = decimal(node.path("referenceAudioClipDurationSeconds"));
        capability.maxFileSizeMb = decimal(node.path(KEY_MAX_FILE_SIZE_MB));
        capability.formats = readFormats(node);
        return capability;
    }

    public static List<ReferenceAudioInput> limit(
            List<ReferenceAudioInput> audios, AiModelConfigVo modelConfig, String providerTag) {
        if (CollectionUtil.isEmpty(audios)) {
            return new ArrayList<>();
        }
        int max = readCapability(modelConfig).getMaxCount();
        List<ReferenceAudioInput> result = new ArrayList<>(audios);
        if (max >= 0 && result.size() > max) {
            log.info(Messages.get(
                    "log.application_core.media.provider.reference_audio_limiter.2", providerTag, max, result.size()));
            throw new ServiceException(Messages.get("error.application_core.media.provider.reference_audio_limiter.1"));
        }
        reindex(result);
        return result;
    }

    public static void reindex(List<ReferenceAudioInput> audios) {
        if (CollectionUtil.isEmpty(audios)) {
            return;
        }
        int index = 1;
        for (ReferenceAudioInput audio : audios) {
            if (Objects.nonNull(audio)) {
                audio.setIndex(index++);
            }
        }
    }

    public static boolean isProbeableFormat(String format) {
        return StrUtil.isNotBlank(format)
                && PROBEABLE_FORMATS.contains(StrUtil.trim(format).toLowerCase(Locale.ROOT));
    }

    public static List<String> probeableFormats() {
        return PROBEABLE_FORMATS;
    }

    private static List<String> readFormats(JsonNode node) {
        List<String> formats = new ArrayList<>();
        JsonNode array = node.path(KEY_REFERENCE_AUDIO_FORMATS);
        if (!array.isArray()) {
            return formats;
        }
        for (JsonNode item : array) {
            String value = StrUtil.trimToNull(item.asText(null));
            if (StrUtil.isNotBlank(value)) {
                formats.add(value.toLowerCase(Locale.ROOT));
            }
        }
        return formats;
    }

    private static BigDecimal decimal(JsonNode node) {
        return node.isNumber() ? node.decimalValue() : BigDecimal.ZERO;
    }

    @Getter
    public static final class ReferenceAudioCapability {

        private boolean supported;

        private boolean required;

        private boolean generatedAudioRequired = true;

        private int maxCount;

        private BigDecimal minDurationSeconds = BigDecimal.ZERO;

        private BigDecimal maxDurationSeconds = BigDecimal.ZERO;

        private BigDecimal maxTotalDurationSeconds = BigDecimal.ZERO;

        private BigDecimal clipDurationSeconds = BigDecimal.ZERO;

        private BigDecimal maxFileSizeMb = BigDecimal.ZERO;

        private List<String> formats = new ArrayList<>();

        public boolean isUsable() {
            return supported && (maxCount == -1 || maxCount > 0) && CollectionUtil.isNotEmpty(formats);
        }

        public boolean isIncomplete() {
            return supported && !isUsable();
        }

        public boolean acceptsFormat(String format) {
            if (CollectionUtil.isEmpty(formats)) {
                return false;
            }
            if (formats.contains("*")) {
                return true;
            }
            return StrUtil.isNotBlank(format)
                    && formats.contains(StrUtil.trim(format).toLowerCase(Locale.ROOT));
        }

        public boolean acceptsDuration(Integer durationMs) {
            if (Objects.isNull(durationMs) || durationMs <= 0) {
                return false;
            }
            BigDecimal millis = BigDecimal.valueOf(durationMs);
            if (minDurationSeconds.signum() > 0
                    && millis.compareTo(minDurationSeconds.multiply(BigDecimal.valueOf(1000))) < 0) {
                return false;
            }
            return maxDurationSeconds.signum() <= 0
                    || effectiveDurationMs(durationMs).compareTo(maxDurationSeconds.multiply(BigDecimal.valueOf(1000)))
                            <= 0;
        }

        public BigDecimal effectiveDurationMs(Integer durationMs) {
            BigDecimal millis = BigDecimal.valueOf(durationMs);
            return clipDurationSeconds.signum() > 0
                    ? millis.min(clipDurationSeconds.multiply(BigDecimal.valueOf(1000)))
                    : millis;
        }

        public boolean acceptsFileSize(Long fileSizeBytes) {
            if (Objects.isNull(fileSizeBytes) || fileSizeBytes <= 0 || maxFileSizeMb.signum() <= 0) {
                return true;
            }
            BigDecimal limit = maxFileSizeMb.multiply(BigDecimal.valueOf(1024L * 1024L));
            return BigDecimal.valueOf(fileSizeBytes).compareTo(limit) <= 0;
        }
    }
}

package cn.tolim.righthand.application.core.media.util;

import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput;
import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ReferenceVideoCapabilityValidator {
    private static final BigDecimal MILLIS_PER_SECOND = BigDecimal.valueOf(1000);
    private static final BigDecimal BYTES_PER_MB = BigDecimal.valueOf(1024 * 1024);

    private ReferenceVideoCapabilityValidator() {}

    public static void validate(MediaVideoGenerateRequest request, JsonNode rule) {
        validate(request, rule, true);
    }

    public static void validate(MediaVideoGenerateRequest request, JsonNode rule, boolean requireMetadata) {
        List<ReferenceVideoInput> inputs = request.getResolvedReferenceVideos();
        if (rule == null || !rule.isObject() || inputs == null || inputs.isEmpty()) return;
        BigDecimal totalSeconds = BigDecimal.ZERO;
        for (ReferenceVideoInput input : inputs) {
            if (input == null || !input.isTrusted() || input.getDurationMs() == null || input.getDurationMs() <= 0) {
                if (requireMetadata) throw invalid("视频元数据不可用");
                continue;
            }
            BigDecimal seconds = BigDecimal.valueOf(input.getDurationMs()).divide(MILLIS_PER_SECOND);
            range(rule, "referenceVideoMinDurationSeconds", null, seconds, "参考视频时长超限");
            BigDecimal clip = number(rule, "referenceVideoClipDurationSeconds");
            BigDecimal counted = clip == null || clip.signum() <= 0 ? seconds : seconds.min(clip);
            range(rule, null, "referenceVideoMaxDurationSeconds", counted, "参考视频时长超限");
            totalSeconds = totalSeconds.add(counted);
            if (!requireMetadata) continue;
            range(
                    rule,
                    null,
                    "referenceVideoMaxSizeMB",
                    input.getFileSizeBytes() == null
                            ? null
                            : BigDecimal.valueOf(input.getFileSizeBytes()).divide(BYTES_PER_MB),
                    "参考视频大小超限");
            range(
                    rule,
                    null,
                    "referenceVideoMaxFileSizeMb",
                    input.getFileSizeBytes() == null
                            ? null
                            : BigDecimal.valueOf(input.getFileSizeBytes()).divide(BYTES_PER_MB),
                    "参考视频大小超限");
            range(
                    rule,
                    "referenceVideoMinDimensionPixels",
                    "referenceVideoMaxDimensionPixels",
                    decimal(input.getWidth()),
                    "参考视频尺寸超限");
            range(
                    rule,
                    "referenceVideoMinDimensionPixels",
                    "referenceVideoMaxDimensionPixels",
                    decimal(input.getHeight()),
                    "参考视频尺寸超限");
            BigDecimal pixels = input.getWidth() != null
                            && input.getHeight() != null
                            && input.getWidth() > 0
                            && input.getHeight() > 0
                    ? BigDecimal.valueOf(input.getWidth()).multiply(BigDecimal.valueOf(input.getHeight()))
                    : null;
            range(rule, "referenceVideoMinPixels", "referenceVideoMaxPixels", pixels, "参考视频像素超限");
            BigDecimal ratio = input.getWidth() != null && input.getHeight() != null && input.getHeight() > 0
                    ? BigDecimal.valueOf(input.getWidth())
                            .divide(BigDecimal.valueOf(input.getHeight()), 12, java.math.RoundingMode.HALF_UP)
                    : null;
            range(rule, "referenceVideoMinAspectRatio", "referenceVideoMaxAspectRatio", ratio, "参考视频比例超限");
            range(rule, "referenceVideoMinWidth", "referenceVideoMaxWidth", decimal(input.getWidth()), "参考视频宽度超限");
            range(rule, "referenceVideoMinHeight", "referenceVideoMaxHeight", decimal(input.getHeight()), "参考视频高度超限");
            range(rule, "referenceVideoMinFps", "referenceVideoMaxFps", input.getFps(), "参考视频帧率超限");
            JsonNode formats = rule.get("referenceVideoFormats");
            if (formats != null && formats.isArray() && !formats.isEmpty()) {
                String format = normalizeFormat(input.getFormat());
                boolean accepted = false;
                for (JsonNode allowed : formats) {
                    if (allowed.isTextual()
                            && ("*".equals(allowed.asText())
                                    || normalizeFormat(allowed.asText()).equals(format))) accepted = true;
                }
                if (!accepted || format.isEmpty()) throw invalid("参考视频格式不支持");
            }
        }
        range(rule, null, "referenceVideoMaxTotalDurationSeconds", totalSeconds, "参考视频总时长超限");
        BigDecimal combined = totalSeconds;
        if (request.getDurationSeconds() != null && request.getDurationSeconds() > 0) {
            combined = combined.add(BigDecimal.valueOf(request.getDurationSeconds()));
        } else if (request.getDurationSeconds() != null && request.getDurationSeconds() == -1) {
            return;
        } else if (number(rule, "maxInputOutputVideoDurationSeconds") != null && requireMetadata) {
            throw invalid("请指定输出时长");
        }
        range(rule, null, "maxInputOutputVideoDurationSeconds", combined, "输入输出总时长超限");
    }

    private static BigDecimal decimal(Integer value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    private static void range(JsonNode rule, String minKey, String maxKey, BigDecimal value, String message) {
        BigDecimal min = number(rule, minKey);
        BigDecimal max = number(rule, maxKey);
        if (min == null && max == null) return;
        if (value == null) throw invalid("视频元数据不可用");
        if ((min != null && value.compareTo(min) < 0) || (max != null && value.compareTo(max) > 0)) {
            throw invalid(message);
        }
    }

    private static ServiceException invalid(String message) {
        log.info("参考视频前置校验未通过: {}", message);
        return TaskErrorPresentation.fromCode(TaskErrorCode.USER_INPUT_INVALID, message);
    }

    private static BigDecimal number(JsonNode rule, String key) {
        JsonNode node = key == null ? null : rule.get(key);
        return node != null && node.isNumber() && node.decimalValue().signum() > 0 ? node.decimalValue() : null;
    }

    private static String normalizeFormat(String value) {
        if (value == null) return "";
        String normalized = value.trim().toLowerCase(Locale.ROOT).replaceFirst("^video/", "");
        return "quicktime".equals(normalized) ? "mov" : normalized;
    }
}

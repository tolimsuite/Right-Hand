package cn.tolim.righthand.application.core.billing.estimate;

import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.model.BillingRule;
import cn.tolim.righthand.application.core.billing.model.VideoTokenEstimateRule;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class TokenBillingEstimateStrategy implements BillingEstimateStrategy {

    @Override
    public void enrichEstimate(BillingInput billingInput, AiModelConfigVo modelConfig) {
        if (billingInput == null || billingInput.getParams() == null) {
            return;
        }
        Map<String, Object> params = billingInput.getParams();
        String mediaType = billingInput.getMediaType();
        String modelCode = modelConfig != null ? modelConfig.getModelCode() : null;

        if ("TEXT".equalsIgnoreCase(mediaType)) {
            return;
        }

        if ("IMAGE".equalsIgnoreCase(mediaType)) {
            enrichForImageToken(
                    params,
                    modelConfig != null && CharSequenceUtil.isNotBlank(modelConfig.getRealModelCode())
                            ? modelConfig.getRealModelCode()
                            : modelCode);
            return;
        }
        if ("VIDEO".equalsIgnoreCase(mediaType)) {
            enrichForVideoToken(params, modelConfig);
        }
    }

    private void enrichForVideoToken(Map<String, Object> params, AiModelConfigVo modelConfig) {
        if (modelConfig == null || CharSequenceUtil.isBlank(modelConfig.getBillingRuleJson())) {
            return;
        }
        BillingRule billingRule;
        try {
            billingRule = JSONUtil.toBean(modelConfig.getBillingRuleJson(), BillingRule.class);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.billing.estimate.token_billing_estimate_strategy.1",
                    modelConfig.getModelCode(),
                    ex.getMessage()));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.estimate.token_billing_estimate_strategy.1"));
        }
        VideoTokenEstimateRule rule = billingRule == null ? null : billingRule.getVideoTokenEstimate();
        if (!isUsableVideoRule(rule)) {
            if (billingRule != null && "VIDEO".equalsIgnoreCase(billingRule.getChargeType())) {
                log.error(Messages.get(
                        "log.application_core.billing.estimate.token_billing_estimate_strategy.2",
                        modelConfig.getModelCode()));
                throw new ServiceException(
                        Messages.get("error.application_core.billing.estimate.token_billing_estimate_strategy.1"));
            }
            return;
        }

        int outputSeconds = Boolean.TRUE.equals(params.get("autoDuration"))
                ? rule.getAutoDurationMaxSeconds()
                : Math.max(1, safeGetInt(params, "duration", rule.getAutoDurationMaxSeconds()));
        int inputSeconds = 0;
        if (safeGetInt(params, "inputVideoCount", 0) > 0) {
            inputSeconds = Math.max(rule.getInputVideoMaxSeconds(), 0);
        }

        int[] dimensions = resolveVideoDimensions(rule, params);
        if (dimensions == null) {
            log.error(Messages.get(
                    "log.application_core.billing.estimate.token_billing_estimate_strategy.3",
                    modelConfig.getModelCode(),
                    strParam(params, "resolution"),
                    strParam(params, "aspectRatio")));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.estimate.token_billing_estimate_strategy.1"));
        }
        int tokens = estimatePixelVideoTokens(
                dimensions[0],
                dimensions[1],
                rule.getFramesPerSecond(),
                rule.getTokenDivisor(),
                outputSeconds,
                inputSeconds,
                rule.getMinimumInputSecondsNumerator(),
                rule.getMinimumInputSecondsDenominator());
        params.put("inputTokens", 0);
        params.put("outputTokens", tokens);
        params.put("estimatedOutputVideoSeconds", outputSeconds);
        params.put("estimatedInputVideoSeconds", inputSeconds);
        log.info(Messages.get(
                "log.application_core.billing.estimate.token_billing_estimate_strategy.4",
                modelConfig.getModelCode(),
                strParam(params, "resolution"),
                strParam(params, "aspectRatio"),
                outputSeconds,
                inputSeconds,
                tokens));
    }

    private boolean isUsableVideoRule(VideoTokenEstimateRule rule) {
        return rule != null
                && "PIXEL_FPS".equalsIgnoreCase(rule.getStrategy())
                && rule.getFramesPerSecond() != null
                && rule.getFramesPerSecond() > 0
                && rule.getTokenDivisor() != null
                && rule.getTokenDivisor() > 0
                && rule.getAutoDurationMaxSeconds() != null
                && rule.getAutoDurationMaxSeconds() > 0
                && rule.getDimensions() != null
                && !rule.getDimensions().isEmpty();
    }

    private int[] resolveVideoDimensions(VideoTokenEstimateRule rule, Map<String, Object> params) {
        String resolution = strParam(params, "resolution");
        Map<String, int[]> ratios = null;
        String resolvedResolution = null;
        if (resolution != null) {
            for (Map.Entry<String, Map<String, int[]>> entry :
                    rule.getDimensions().entrySet()) {
                if (entry.getKey().equalsIgnoreCase(resolution)) {
                    ratios = entry.getValue();
                    resolvedResolution = entry.getKey();
                    break;
                }
            }
        }
        if (ratios == null && CharSequenceUtil.isNotBlank(rule.getFallbackResolution())) {
            for (Map.Entry<String, Map<String, int[]>> entry :
                    rule.getDimensions().entrySet()) {
                if (entry.getKey().equalsIgnoreCase(rule.getFallbackResolution())) {
                    ratios = entry.getValue();
                    resolvedResolution = entry.getKey();
                    break;
                }
            }
        }
        if (ratios == null || ratios.isEmpty()) {
            return null;
        }
        params.put("resolution", resolvedResolution);
        String ratio = strParam(params, "aspectRatio");
        if (ratio == null || "adaptive".equalsIgnoreCase(ratio)) {
            ratio = "default";
        }
        int[] result = ratios.get(ratio);
        return result != null ? result : ratios.get("default");
    }

    static int estimatePixelVideoTokens(
            int width,
            int height,
            int fps,
            int divisor,
            int outputSeconds,
            int inputSeconds,
            Integer minimumInputNumerator,
            Integer minimumInputDenominator) {
        int billedInputSeconds = Math.max(inputSeconds, 0);
        if (billedInputSeconds > 0
                && minimumInputNumerator != null
                && minimumInputNumerator > 0
                && minimumInputDenominator != null
                && minimumInputDenominator > 0) {
            int minimum =
                    (outputSeconds * minimumInputNumerator + minimumInputDenominator - 1) / minimumInputDenominator;
            billedInputSeconds = Math.max(billedInputSeconds, minimum);
        }
        long totalSeconds = (long) Math.max(outputSeconds, 0) + billedInputSeconds;
        BigDecimal raw = BigDecimal.valueOf(width)
                .multiply(BigDecimal.valueOf(height))
                .multiply(BigDecimal.valueOf(fps))
                .multiply(BigDecimal.valueOf(totalSeconds))
                .divide(BigDecimal.valueOf(divisor), 0, RoundingMode.HALF_UP);
        return raw.min(BigDecimal.valueOf(Integer.MAX_VALUE)).intValue();
    }

    private void enrichForImageToken(Map<String, Object> params, String modelCode) {
        if (isGeminiImageModel(modelCode)) {
            enrichForGeminiImage(params, modelCode);
            return;
        }
        if (isGptImage2Model(modelCode)) {
            enrichForGptImage2(params, modelCode);
            return;
        }
        if (cn.tolim.righthand.application.core.media.provider.MiniMaxH3ImageOptions.matches(modelCode)) {
            enrichForMiniMaxH3Image(params);
            return;
        }

        enrichFallbackImageToken(params);
    }

    private void enrichForMiniMaxH3Image(Map<String, Object> params) {
        int inputChars = safeGetInt(params, "inputChars", 0);
        int images = Math.max(1, safeGetInt(params, "expectedImageCount", 1));
        int references = safeGetInt(params, "referenceImageCount", 0);
        int pixels = safeGetInt(params, "miniMaxImagePixels", 4096 * 4096);
        int promptTokens = BillingConstants.charsToTokens(inputChars);
        int textTokens = Boolean.TRUE.equals(params.get("miniMaxPromptEnhanced"))
                ? promptTokens + 4096
                : Math.min(promptTokens, 4096);
        int referenceTokens = references * 4096;
        params.put("inputTokens", images * (textTokens + referenceTokens));
        params.put("imageRequestEstimatedTextTokens", images * textTokens);
        params.put("outputTokens", images * Math.max(4096, (pixels + 1023) / 1024));
    }

    private void enrichForGptImage2(Map<String, Object> params, String modelCode) {
        int inputChars = safeGetInt(params, "inputChars", 0);
        int inputTokens = BillingConstants.charsToTokens(inputChars);
        int refImageCount = safeGetInt(params, "referenceImageCount", 0);
        if (refImageCount > 0) {
            inputTokens += refImageCount * BillingConstants.GPT_IMAGE2_INPUT_TOKENS_PER_REF_IMAGE;
        }
        params.put("inputTokens", inputTokens);

        String quality = resolveGptImageQuality(params);
        String orientation = resolveOrientation(params);
        int expectedImageCount =
                Math.max(1, safeGetInt(params, "expectedImageCount", safeGetInt(params, "imageCount", 1)));
        int tokensPerImage;
        if ("gpt-image-2.6-flare".equalsIgnoreCase(modelCode) || "gpt-image-2.6-sunburst".equalsIgnoreCase(modelCode)) {
            String size = strParam(params, "rawSize");
            String[] dimensions =
                    size == null ? new String[0] : size.toLowerCase().split("x");
            int width = dimensions.length == 2 ? Integer.parseInt(dimensions[0]) : 2880;
            int height = dimensions.length == 2 ? Integer.parseInt(dimensions[1]) : 2880;
            tokensPerImage = BillingConstants.gptImage26OutputTokens(quality, width, height);
        } else {
            tokensPerImage = BillingConstants.gptImage2OutputTokens(quality, orientation);
        }
        int estimatedOutputTokens = tokensPerImage * expectedImageCount;
        params.put("outputTokens", estimatedOutputTokens);
        params.put("estimatedOutputChars", 0);
        params.put("totalChars", inputChars);

        log.info(Messages.get(
                "log.application_core.billing.estimate.token_billing_estimate_strategy.5",
                modelCode,
                quality,
                orientation,
                tokensPerImage,
                expectedImageCount,
                refImageCount,
                inputTokens,
                estimatedOutputTokens));
    }

    private void enrichForGeminiImage(Map<String, Object> params, String modelCode) {
        int inputChars = safeGetInt(params, "inputChars", 0);
        int inputTokens = BillingConstants.charsToTokens(inputChars);
        params.put("inputTokens", inputTokens);

        String resolution = resolveImageSizeTier(params);
        String aspectRatio = resolveAspectRatio(params);
        int expectedImageCount =
                Math.max(1, safeGetInt(params, "expectedImageCount", safeGetInt(params, "imageCount", 1)));
        int tokensPerImage = BillingConstants.geminiImageOutputTokens(modelCode, resolution, aspectRatio);
        int estimatedOutputTokens = tokensPerImage * expectedImageCount;
        params.put("outputTokens", estimatedOutputTokens);
        params.put("estimatedOutputChars", 0);
        params.put("totalChars", inputChars);

        log.info(Messages.get(
                "log.application_core.billing.estimate.token_billing_estimate_strategy.6",
                modelCode,
                resolution,
                aspectRatio,
                tokensPerImage,
                expectedImageCount,
                inputTokens,
                estimatedOutputTokens));
    }

    private void enrichFallbackImageToken(Map<String, Object> params) {
        int inputChars = safeGetInt(params, "inputChars", 0);
        int inputTokens = BillingConstants.charsToTokens(inputChars);
        params.put("inputTokens", inputTokens);
        int outputTokens = BillingConstants.charsToTokens(BillingConstants.DEFAULT_ESTIMATED_OUTPUT_CHARS);
        params.put("outputTokens", outputTokens);
        params.put("estimatedOutputChars", 0);
        params.put("totalChars", inputChars);
    }

    private boolean isGeminiImageModel(String modelCode) {
        if (CharSequenceUtil.isBlank(modelCode)) {
            return false;
        }
        String lower = modelCode.toLowerCase();
        return lower.contains("gemini") && lower.contains("image");
    }

    private boolean isGptImage2Model(String modelCode) {
        if (CharSequenceUtil.isBlank(modelCode)) {
            return false;
        }
        return modelCode.toLowerCase().contains("gpt-image");
    }

    private String resolveGptImageQuality(Map<String, Object> params) {
        Object q = params.get("quality");
        if (q != null) {
            String s = String.valueOf(q).trim();
            if (!s.isEmpty()) {
                return s;
            }
        }
        return "high";
    }

    private String resolveOrientation(Map<String, Object> params) {
        String fromSize = orientationFromSize(strParam(params, "rawSize"));
        if (fromSize != null) {
            return fromSize;
        }
        String ratio = strParam(params, "aspectRatio");
        if (ratio == null) {
            ratio = strParam(params, "ratio");
        }
        String fromRatio = orientationFromRatio(ratio);
        if (fromRatio != null) {
            return fromRatio;
        }
        return "square";
    }

    private String orientationFromSize(String size) {
        if (CharSequenceUtil.isBlank(size)) {
            return null;
        }
        String[] dims = size.trim().split("[*xX×]");
        if (dims.length != 2) {
            return null;
        }
        try {
            int w = Integer.parseInt(dims[0].trim());
            int h = Integer.parseInt(dims[1].trim());
            if (w <= 0 || h <= 0) {
                return null;
            }
            if (w == h) {
                return "square";
            }
            return w > h ? "landscape" : "portrait";
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String orientationFromRatio(String ratio) {
        if (CharSequenceUtil.isBlank(ratio)) {
            return null;
        }
        String[] parts = ratio.trim().split(":");
        if (parts.length != 2) {
            return null;
        }
        try {
            int w = Integer.parseInt(parts[0].trim());
            int h = Integer.parseInt(parts[1].trim());
            if (w <= 0 || h <= 0) {
                return null;
            }
            if (w == h) {
                return "square";
            }
            return w > h ? "landscape" : "portrait";
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String strParam(Map<String, Object> params, String key) {
        if (params == null || key == null) {
            return null;
        }
        Object val = params.get(key);
        if (val == null) {
            return null;
        }
        String s = String.valueOf(val).trim();
        return s.isEmpty() ? null : s;
    }

    private String resolveImageSizeTier(Map<String, Object> params) {
        Object imageSizeObj = params.get("imageSize");
        if (imageSizeObj != null) {
            String imageSize = String.valueOf(imageSizeObj).trim().toUpperCase();
            if (isValidSizeTier(imageSize)) {
                return imageSize;
            }
        }
        Object rawSizeObj = params.get("rawSize");
        if (rawSizeObj != null) {
            String rawSize = String.valueOf(rawSizeObj).trim().toUpperCase();
            if (isValidSizeTier(rawSize)) {
                return rawSize;
            }
        }
        return "2K";
    }

    private boolean isValidSizeTier(String value) {
        return "512".equals(value) || "1K".equals(value) || "2K".equals(value) || "4K".equals(value);
    }

    private String resolveAspectRatio(Map<String, Object> params) {
        Object arObj = params.get("aspectRatio");
        if (arObj != null) {
            String ar = String.valueOf(arObj).trim();
            if (!ar.isEmpty()) {
                return ar;
            }
        }
        Object ratioObj = params.get("ratio");
        if (ratioObj != null) {
            String ratio = String.valueOf(ratioObj).trim();
            if (!ratio.isEmpty()) {
                return ratio;
            }
        }
        return "1:1";
    }

    private int safeGetInt(Map<String, Object> params, String key, int defaultValue) {
        if (params == null) {
            return defaultValue;
        }
        Object val = params.get(key);
        if (val == null) {
            return defaultValue;
        }
        if (val instanceof Number) {
            return ((Number) val).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(val));
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }
}

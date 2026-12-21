package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ReferenceImageLimiter {

    private ReferenceImageLimiter() {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String KEY_MAX_REFERENCE_IMAGES = "maxReferenceImages";

    private static final String KEY_MIN_REFERENCE_IMAGES = "minReferenceImages";

    private static final int UNLIMITED = Integer.MAX_VALUE;

    public static final int FORBID = 0;

    public static int resolveMax(AiModelConfigVo modelConfig, int fallbackMax) {
        Integer configured = readMaxFromCapability(modelConfig);
        if (configured == null) {
            return fallbackMax > 0 ? fallbackMax : UNLIMITED;
        }
        if (configured < 0) {
            return UNLIMITED;
        }
        return configured;
    }

    public static Integer readMaxFromCapability(AiModelConfigVo modelConfig) {
        return readMaxFromCapabilityJson(modelConfig == null ? null : modelConfig.getCapabilityJson());
    }

    public static Integer readMaxFromCapabilityJson(String capabilityJson) {
        if (StrUtil.isBlank(capabilityJson)) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(capabilityJson).get(KEY_MAX_REFERENCE_IMAGES);
            if (node != null && node.isInt()) {
                return node.intValue();
            }
            if (node != null && node.isNumber()) {
                return (int) Math.floor(node.doubleValue());
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.media.provider.reference_image_limiter.1", e.getMessage()));
        }
        return null;
    }

    public static int readMinFromCapabilityJson(String capabilityJson) {
        if (StrUtil.isBlank(capabilityJson)) {
            return 0;
        }
        try {
            JsonNode node = MAPPER.readTree(capabilityJson).get(KEY_MIN_REFERENCE_IMAGES);
            if (node != null && node.isNumber()) {
                int value = (int) Math.floor(node.doubleValue());
                return Math.max(value, 0);
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.media.provider.reference_image_limiter.2", e.getMessage()));
        }
        return 0;
    }

    public static int resolveDisplayMax(String modelType, String capabilityJson) {
        if (!"image".equals(modelType) && !"video".equals(modelType)) {
            return 0;
        }
        Integer configured = readMaxFromCapabilityJson(capabilityJson);
        if (configured == null || configured < 0) {
            return 999;
        }
        return configured;
    }

    public static List<String> limit(
            List<String> images, AiModelConfigVo modelConfig, int fallbackMax, String providerTag) {
        if (images == null || images.isEmpty()) {
            return images == null ? new ArrayList<>() : images;
        }
        int max = resolveMax(modelConfig, fallbackMax);
        if (images.size() <= max) {
            return images;
        }
        log.info(Messages.get(
                "log.application_core.media.provider.reference_image_limiter.3", providerTag, max, images.size()));
        throw new ServiceException(
                max == FORBID
                        ? Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.10")
                        : Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.4"));
    }
}

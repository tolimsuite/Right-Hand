package cn.tolim.righthand.application.core.billing.service.impl;

import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.dto.BillingQuoteRequest;
import cn.tolim.righthand.application.core.billing.dto.ImagePricingQuotePayload;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteService;
import cn.tolim.righthand.application.core.billing.service.BusinessBillingQuoteAdapter;
import cn.tolim.righthand.application.core.billing.util.BillingInputExtractor;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuotePreparer;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityValidator;
import cn.tolim.righthand.application.core.media.util.ModelInputCapabilityValidator;
import cn.tolim.righthand.application.core.project.service.IUserProjectBusinessService;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BillingQuoteServiceImpl implements BillingQuoteService {
    private static final int MAX_PAYLOAD_BYTES = 64 * 1024;
    private static final String TYPE_IMAGE = "MEDIA_IMAGE";
    private static final String TYPE_IMAGE_PRICING = "MEDIA_IMAGE_PRICING";
    private static final String TYPE_VIDEO = "MEDIA_VIDEO";
    private static final String TYPE_TEXT = "MEDIA_TEXT";
    private static final String TYPE_AUDIO = "MEDIA_AUDIO";

    private final ObjectMapper objectMapper;
    private final MediaBillingQuotePreparer mediaBillingQuotePreparer;
    private final BillingPreHoldCalculationService billingPreHoldCalculationService;
    private final BillingQuoteAssembler billingQuoteAssembler;
    private final IAiModelConfigService aiModelConfigService;
    private final IUserProjectBusinessService userProjectBusinessService;
    private final List<BusinessBillingQuoteAdapter> businessQuoteAdapters;
    private final Validator validator;

    @Override
    public BillingQuoteVO quote(BillingQuoteRequest request, Long userId) {
        if (request == null || userId == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.1"));
        }
        JsonNode payload = request.getPayload();
        if (payload == null || payload.isNull() || !payload.isObject()) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.asset_extract_billing_quote_adapter.1"));
        }
        if (payload.toString().getBytes(StandardCharsets.UTF_8).length > MAX_PAYLOAD_BYTES) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.2"));
        }
        String quoteType = Objects.toString(request.getQuoteType(), "").trim().toUpperCase(Locale.ROOT);
        if (TYPE_IMAGE_PRICING.equals(quoteType)) {
            if (request.getQuantity() != null && request.getQuantity() != 1) {
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.3"));
            }
            return quoteImagePricing(payload, userId);
        }
        if (!quoteType.startsWith("MEDIA_")) {
            if (request.getQuantity() != null && request.getQuantity() != 1) {
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.4"));
            }
            return businessQuoteAdapters.stream()
                    .filter(adapter -> adapter.supports(quoteType))
                    .findFirst()
                    .orElseThrow(() -> new ServiceException(
                            Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.5")))
                    .quote(quoteType, payload, userId);
        }
        rejectBatchPayload(payload);
        PreparedMediaBillingInput prepared = switch (quoteType) {
            case TYPE_IMAGE -> prepareImage(payload, userId);
            case TYPE_VIDEO -> prepareVideo(payload, userId);
            case TYPE_TEXT -> prepareText(payload, userId);
            case TYPE_AUDIO -> prepareAudio(payload, userId);
            default ->
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.5"));
        };
        BillingCalcResult result =
                billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
        if (result == null || !result.isMatched()) {
            throw new ServiceException(
                    result == null
                            ? Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4")
                            : result.getErrorMessage());
        }
        int quantity = request.getQuantity() == null ? 1 : request.getQuantity();
        return billingQuoteAssembler.single(quoteType, prepared.modelConfig(), result, quantity);
    }

    private PreparedMediaBillingInput prepareImage(JsonNode payload, Long userId) {
        MediaImageGenerateRequest media = convertAndValidate(payload, MediaImageGenerateRequest.class);
        media.setUserId(userId);
        assertProjectOwnership(media.getProjectId(), userId);
        return mediaBillingQuotePreparer.prepareImageBilling(media);
    }

    private BillingQuoteVO quoteImagePricing(JsonNode payload, Long userId) {
        ImagePricingQuotePayload pricing = convertAndValidate(payload, ImagePricingQuotePayload.class);
        String mode = pricing.getGenerateMode().trim().toUpperCase(Locale.ROOT);
        String capabilityCode = "TEXT_TO_IMAGE".equals(mode) ? "text_to_image" : "image_to_image";
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectByModelCodeForUser(pricing.getModelCode(), userId, capabilityCode);
        if (modelConfig == null || !"image".equalsIgnoreCase(modelConfig.getModelType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.6"));
        }
        MediaImageGenerateRequest media = buildPricingImageRequest(pricing, modelConfig);
        ModelInputCapabilityValidator.validateRawImageInputs(modelConfig, media);
        ModelInputCapabilityValidator.normalizeAndValidateImage(modelConfig, media);
        ModelCapabilityValidator.normalizeImageAspectRatio(modelConfig, media);
        ModelCapabilityValidator.validateImage(modelConfig, media);
        BillingInput input = BillingInputExtractor.fromImageRequest(
                media, modelConfig.getModelCode(), modelConfig.getMaxOutputCount(), modelConfig);
        BillingCalcResult result = billingPreHoldCalculationService.calculate(modelConfig, input);
        if (result == null || !result.isMatched()) {
            throw new ServiceException(
                    result == null
                            ? Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4")
                            : result.getErrorMessage());
        }
        String meterType =
                result.getSnapshot() == null ? null : result.getSnapshot().getMeterType();
        BigDecimal amount = result.getAmount();
        if ("TOKEN".equalsIgnoreCase(meterType)
                && (amount == null
                        || amount.signum() < 0
                        || (amount.signum() == 0 && !Boolean.TRUE.equals(modelConfig.getIsFree())))) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.7"));
        }
        return billingQuoteAssembler.single(TYPE_IMAGE_PRICING, modelConfig, result, 1);
    }

    private MediaImageGenerateRequest buildPricingImageRequest(
            ImagePricingQuotePayload pricing, AiModelConfigVo modelConfig) {
        Integer requestedCount = pricing.getExpectedImageCount();
        if (requestedCount == null) {
            requestedCount = pricing.getImageCount();
        }
        if (pricing.getExpectedImageCount() != null
                && pricing.getImageCount() != null
                && !Objects.equals(pricing.getExpectedImageCount(), pricing.getImageCount())) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.8"));
        }
        int outputCount = requestedCount == null ? 1 : requestedCount;
        String mode = pricing.getGenerateMode().trim().toUpperCase(Locale.ROOT);
        boolean imageEdit = "IMAGE_EDIT".equals(mode) || "IMAGE_TO_IMAGE".equals(mode);
        int referenceCount = pricing.getReferenceImageCount() == null ? 0 : pricing.getReferenceImageCount();
        if (!imageEdit && referenceCount > 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.9"));
        }
        if (imageEdit) {
            int minimum = Math.max(1, ReferenceImageLimiter.readMinFromCapabilityJson(modelConfig.getCapabilityJson()));
            referenceCount = Math.max(referenceCount, minimum);
        }
        Integer maxReferenceImages = ReferenceImageLimiter.readMaxFromCapability(modelConfig);
        if (referenceCount > 0
                && (Boolean.FALSE.equals(modelConfig.getSupportsImageInput())
                        || Integer.valueOf(0).equals(maxReferenceImages))) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.10"));
        }
        if (maxReferenceImages != null && maxReferenceImages > 0 && referenceCount > maxReferenceImages) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.11"));
        }

        Map<String, Object> options = new LinkedHashMap<>();
        if (pricing.getResolution() != null && !pricing.getResolution().isBlank()) {
            options.put("resolution", pricing.getResolution().trim());
        }
        if (pricing.getAspectRatio() != null && !pricing.getAspectRatio().isBlank()) {
            options.put("aspectRatio", pricing.getAspectRatio().trim());
        }
        options.put("n", outputCount);
        if (referenceCount > 0) {
            List<String> references = new ArrayList<>(referenceCount);
            for (int index = 0; index < referenceCount; index++) {
                references.add("quote-reference-" + index);
            }
            options.put("referenceImages", references);
        }
        MediaImageGenerateRequest media = new MediaImageGenerateRequest();
        media.setModelName(modelConfig.getModelCode());
        media.setPrompt(
                pricing.getPrompt() == null || pricing.getPrompt().isBlank()
                        ? "图片报价"
                        : pricing.getPrompt().trim());
        String effectiveSize = pricing.getSize();
        if ((effectiveSize == null || effectiveSize.isBlank())
                && pricing.getResolution() != null
                && !pricing.getResolution().isBlank()) {
            effectiveSize = pricing.getResolution().trim();
        }
        media.setSize(effectiveSize);
        media.setExpectedImageCount(outputCount);
        media.setOptions(options);
        return media;
    }

    private PreparedMediaBillingInput prepareVideo(JsonNode payload, Long userId) {
        MediaVideoGenerateRequest media = convertAndValidate(payload, MediaVideoGenerateRequest.class);
        media.setUserId(userId);
        media.setParentTaskId(null);
        assertProjectOwnership(media.getProjectId(), userId);
        return mediaBillingQuotePreparer.prepareVideoBilling(media);
    }

    private PreparedMediaBillingInput prepareText(JsonNode payload, Long userId) {
        MediaTextGenerateRequest media = convertAndValidate(payload, MediaTextGenerateRequest.class);
        media.setUserId(userId);
        media.setBillingExempt(Boolean.FALSE);
        media.setCallId(null);
        media.setBillingAttemptId(null);
        media.setCallIdentity(null);
        assertProjectOwnership(media.getProjectId(), userId);
        return mediaBillingQuotePreparer.prepareTextBilling(media);
    }

    private PreparedMediaBillingInput prepareAudio(JsonNode payload, Long userId) {
        MediaAudioGenerateRequest media = convertAndValidate(payload, MediaAudioGenerateRequest.class);
        media.setUserId(userId);
        media.setParentTaskId(null);
        media.setPreviewMode(false);
        assertProjectOwnership(media.getProjectId(), userId);
        return mediaBillingQuotePreparer.prepareAudioBilling(media);
    }

    private <T> T convertAndValidate(JsonNode payload, Class<T> type) {
        try {
            T value = objectMapper.treeToValue(payload, type);
            ConstraintViolation<T> violation = validator.validate(value).stream()
                    .sorted(java.util.Comparator.comparing(
                            item -> item.getPropertyPath().toString()))
                    .findFirst()
                    .orElse(null);
            if (violation != null) {
                throw new ServiceException(violation.getMessage());
            }
            return value;
        } catch (JsonProcessingException e) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.asset_extract_billing_quote_adapter.1"));
        }
    }

    private void rejectBatchPayload(JsonNode payload) {
        if (payload.has("items") || payload.has("requests") || payload.has("tasks") || payload.has("batchItems")) {
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.12"));
        }
    }

    private void assertProjectOwnership(Long projectId, Long userId) {
        if (projectId != null && userProjectBusinessService.selectUserProjectById(projectId, userId) == null) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
    }
}

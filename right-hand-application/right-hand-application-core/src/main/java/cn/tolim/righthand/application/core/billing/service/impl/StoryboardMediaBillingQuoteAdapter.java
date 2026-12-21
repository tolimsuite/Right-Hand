package cn.tolim.righthand.application.core.billing.service.impl;

import cn.tolim.righthand.application.core.billing.service.BusinessBillingQuoteAdapter;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoEdgeGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoFromImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGridGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardImageGenerationService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardVideoGenerationService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StoryboardMediaBillingQuoteAdapter implements BusinessBillingQuoteAdapter {
    private static final Set<String> SUPPORTED = Set.of(
            "STORYBOARD_IMAGE",
            "STORYBOARD_VIDEO",
            "STORYBOARD_VIDEO_IMAGE",
            "STORYBOARD_VIDEO_GRID",
            "STORYBOARD_VIDEO_EDGE");

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final IStoryboardImageGenerationService imageGenerationService;
    private final IStoryboardVideoGenerationService videoGenerationService;

    @Override
    public boolean supports(String quoteType) {
        return SUPPORTED.contains(quoteType);
    }

    @Override
    public BillingQuoteVO quote(String quoteType, JsonNode payload, Long userId) {
        return switch (quoteType) {
            case "STORYBOARD_IMAGE" ->
                imageGenerationService.quoteImage(
                        convertAndValidate(payload, StoryboardImageGenerateRequest.class), userId);
            case "STORYBOARD_VIDEO" ->
                videoGenerationService.quoteVideo(
                        convertAndValidate(payload, StoryboardVideoGenerateRequest.class), userId);
            case "STORYBOARD_VIDEO_IMAGE" ->
                videoGenerationService.quoteVideoFromImage(
                        convertAndValidate(payload, StoryboardVideoFromImageGenerateRequest.class), userId);
            case "STORYBOARD_VIDEO_GRID" ->
                videoGenerationService.quoteVideoFromGrid(
                        convertAndValidate(payload, StoryboardVideoGridGenerateRequest.class), userId);
            case "STORYBOARD_VIDEO_EDGE" ->
                videoGenerationService.quoteVideoFromEdge(
                        convertAndValidate(payload, StoryboardVideoEdgeGenerateRequest.class), userId);
            default ->
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.5"));
        };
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
}

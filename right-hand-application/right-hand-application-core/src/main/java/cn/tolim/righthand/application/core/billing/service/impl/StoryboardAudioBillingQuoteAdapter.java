package cn.tolim.righthand.application.core.billing.service.impl;

import cn.tolim.righthand.application.core.billing.service.BusinessBillingQuoteAdapter;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.storyboard.dto.GenerateAudioRequest;
import cn.tolim.righthand.application.core.storyboard.dto.LipSyncRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardAudioBatchRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardLipSyncBatchRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardAudioBatchService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardLipSyncService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardWorkbenchService;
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
public class StoryboardAudioBillingQuoteAdapter implements BusinessBillingQuoteAdapter {
    private static final Set<String> SUPPORTED = Set.of(
            "STORYBOARD_AUDIO", "STORYBOARD_AUDIO_BATCH",
            "STORYBOARD_LIP_SYNC", "STORYBOARD_LIP_SYNC_BATCH");

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final IStoryboardWorkbenchService storyboardWorkbenchService;
    private final IStoryboardAudioBatchService storyboardAudioBatchService;
    private final IStoryboardLipSyncService storyboardLipSyncService;

    @Override
    public boolean supports(String quoteType) {
        return SUPPORTED.contains(quoteType);
    }

    @Override
    public BillingQuoteVO quote(String quoteType, JsonNode payload, Long userId) {
        return switch (quoteType) {
            case "STORYBOARD_AUDIO" ->
                storyboardWorkbenchService.quoteAudio(convertAndValidate(payload, GenerateAudioRequest.class), userId);
            case "STORYBOARD_AUDIO_BATCH" ->
                storyboardAudioBatchService.quoteBatchAudio(
                        convertAndValidate(payload, StoryboardAudioBatchRequest.class), userId);
            case "STORYBOARD_LIP_SYNC" ->
                storyboardLipSyncService.quoteLipSync(convertAndValidate(payload, LipSyncRequest.class), userId);
            case "STORYBOARD_LIP_SYNC_BATCH" ->
                storyboardLipSyncService.quoteBatchLipSync(
                        convertAndValidate(payload, StoryboardLipSyncBatchRequest.class), userId);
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

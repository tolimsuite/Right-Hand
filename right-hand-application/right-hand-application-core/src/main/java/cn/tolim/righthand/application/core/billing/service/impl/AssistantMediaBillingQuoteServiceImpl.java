package cn.tolim.righthand.application.core.billing.service.impl;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.AudioQuoteView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.ImageQuoteView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.QuoteView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.TextQuoteView;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetViews.VideoQuoteView;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.service.AssistantMediaBillingQuoteService;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.util.AssistantMediaQuoteDigest;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuotePreparer;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Date;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AssistantMediaBillingQuoteServiceImpl implements AssistantMediaBillingQuoteService {

    private static final long QUOTE_TTL_MILLIS = 5 * 60 * 1000L;
    private final MediaBillingQuotePreparer quotePreparer;
    private final BillingPreHoldCalculationService calculationService;

    @Override
    public TextQuoteView quoteText(MediaTextGenerateRequest request) {
        if (request == null || request.getBillingBudgetContext() != null) {
            throw MediaPreparationErrorCode.QUOTE_SNAPSHOT_INVALID.reject(Messages.get(
                    "error.application_core.billing.service.impl.assistant_media_billing_quote_service_impl.1"));
        }
        PreparedMediaBillingInput prepared = quotePreparer.prepareTrustedTextBilling(request);
        AiModelConfigVo modelConfig = prepared.modelConfig();
        BillingInput billingInput = prepared.billingInput();
        String requestDigest = AssistantMediaQuoteDigest.requestDigest(request);
        var identity = AssistantMediaQuoteDigest.newQuoteIdentity(QUOTE_TTL_MILLIS);
        String quoteId = identity.quoteId();
        Date expiresAt = identity.expiresAt();
        BillingCalcResult calculation = calculationService.calculate(modelConfig, billingInput);

        TextQuoteView view = new TextQuoteView();
        view.setNormalizedRequest(request);
        view.setModelCode(modelConfig.getModelCode());
        view.setModelConfigVersion(modelConfig.getConfigVersion());
        view.setBillingVersion(modelConfig.getBillingVersion());
        view.setQuoteId(quoteId);
        view.setRequestDigest(requestDigest);
        view.setExpiresAt(expiresAt);
        if (calculation == null
                || !calculation.isMatched()
                || calculation.getSnapshot() == null
                || calculation.getAmount() == null
                || billingInput.isInputMetadataPending()) {
            view.setHardUpperBoundAvailable(false);
            view.setUnavailableReason(calculation == null ? "计费规则缺失" : calculation.getErrorMessage());
            return view;
        }

        view.setMeterType(calculation.getSnapshot().getMeterType());
        view.setSkuCode(calculation.getSkuCode());
        view.setEstimatedAmount(calculation.getAmount());
        view.setQuotedUpperBound(AssistantMediaQuoteDigest.quotedUpperBound(calculation.getAmount()));
        view.setQuoteDigest(AssistantMediaQuoteDigest.quoteDigest(
                quoteId, requestDigest, expiresAt, modelConfig, billingInput, calculation));
        view.setHardUpperBoundAvailable(true);
        return view;
    }

    @Override
    public ImageQuoteView quoteImage(MediaImageGenerateRequest request) {
        requireUnquoted(request == null ? null : request.getBillingBudgetContext());
        PreparedMediaBillingInput prepared = quotePreparer.prepareTrustedImageBilling(request);
        QuoteProjection quote = quote(request, prepared);
        ImageQuoteView view = new ImageQuoteView();
        copy(quote, view);
        view.setNormalizedRequest(request);
        return view;
    }

    @Override
    public VideoQuoteView quoteVideo(MediaVideoGenerateRequest request) {
        requireUnquoted(request == null ? null : request.getBillingBudgetContext());
        PreparedMediaBillingInput prepared = quotePreparer.prepareTrustedVideoBilling(request);
        QuoteProjection quote = quote(request, prepared);
        VideoQuoteView view = new VideoQuoteView();
        copy(quote, view);
        view.setNormalizedRequest(request);
        return view;
    }

    @Override
    public AudioQuoteView quoteAudio(MediaAudioGenerateRequest request) {
        requireUnquoted(request == null ? null : request.getBillingBudgetContext());
        PreparedMediaBillingInput prepared = quotePreparer.prepareTrustedAudioBilling(request);
        QuoteProjection quote = quote(request, prepared);
        AudioQuoteView view = new AudioQuoteView();
        copy(quote, view);
        view.setNormalizedRequest(request);
        return view;
    }

    private QuoteProjection quote(Object request, PreparedMediaBillingInput prepared) {
        AiModelConfigVo modelConfig = prepared.modelConfig();
        BillingInput billingInput = prepared.billingInput();
        String requestDigest = AssistantMediaQuoteDigest.requestDigest(request);
        var identity = AssistantMediaQuoteDigest.newQuoteIdentity(QUOTE_TTL_MILLIS);
        String quoteId = identity.quoteId();
        Date expiresAt = identity.expiresAt();
        BillingCalcResult calculation = calculationService.calculate(modelConfig, billingInput);
        QuoteProjection projection = new QuoteProjection();
        projection.modelCode = modelConfig.getModelCode();
        projection.modelConfigVersion = modelConfig.getConfigVersion();
        projection.billingVersion = modelConfig.getBillingVersion();
        projection.quoteId = quoteId;
        projection.requestDigest = requestDigest;
        projection.expiresAt = expiresAt;
        if (calculation == null
                || !calculation.isMatched()
                || calculation.getSnapshot() == null
                || calculation.getAmount() == null
                || billingInput.isInputMetadataPending()) {
            projection.unavailableReason =
                    calculation == null ? "billing rule is unavailable" : calculation.getErrorMessage();
            return projection;
        }
        projection.meterType = calculation.getSnapshot().getMeterType();
        projection.skuCode = calculation.getSkuCode();
        projection.estimatedAmount = calculation.getAmount();
        projection.quotedUpperBound = AssistantMediaQuoteDigest.quotedUpperBound(calculation.getAmount());
        projection.quoteDigest = AssistantMediaQuoteDigest.quoteDigest(
                quoteId, requestDigest, expiresAt, modelConfig, billingInput, calculation);
        projection.hardUpperBoundAvailable = true;
        return projection;
    }

    private void requireUnquoted(Object budgetContext) {
        if (budgetContext != null) {
            throw MediaPreparationErrorCode.QUOTE_SNAPSHOT_INVALID.reject(
                    "quote request already contains a budget context");
        }
    }

    private void copy(QuoteProjection source, QuoteView target) {
        target.setModelCode(source.modelCode);
        target.setModelConfigVersion(source.modelConfigVersion);
        target.setBillingVersion(source.billingVersion);
        target.setMeterType(source.meterType);
        target.setSkuCode(source.skuCode);
        target.setQuoteId(source.quoteId);
        target.setRequestDigest(source.requestDigest);
        target.setQuoteDigest(source.quoteDigest);
        target.setEstimatedAmount(source.estimatedAmount);
        target.setQuotedUpperBound(source.quotedUpperBound);
        target.setExpiresAt(source.expiresAt);
        target.setHardUpperBoundAvailable(source.hardUpperBoundAvailable);
        target.setUnavailableReason(source.unavailableReason);
    }

    private static class QuoteProjection {
        private String modelCode;
        private Long modelConfigVersion;
        private Integer billingVersion;
        private String meterType;
        private String skuCode;
        private String quoteId;
        private String requestDigest;
        private String quoteDigest;
        private java.math.BigDecimal estimatedAmount;
        private java.math.BigDecimal quotedUpperBound;
        private Date expiresAt;
        private boolean hardUpperBoundAvailable;
        private String unavailableReason;
    }

    @Override
    public VideoQuoteView quoteFrozenReadOnlyVideo(MediaVideoGenerateRequest request, String approvedRequestDigest) {
        return quoteFrozenReadOnlyVideo(request, approvedRequestDigest, java.util.Map.of());
    }

    @Override
    public VideoQuoteView quoteFrozenReadOnlyVideo(
            MediaVideoGenerateRequest request,
            String approvedRequestDigest,
            java.util.Map<String, cn.tolim.righthand.application.core.media.dto.AuthorizedImageAssetSnapshot>
                    authorizedImages) {
        requireUnquoted(request == null ? null : request.getBillingBudgetContext());
        if (request == null
                || approvedRequestDigest == null
                || !approvedRequestDigest.equals(AssistantMediaQuoteDigest.requestDigest(request)))
            throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_INPUT_CHANGED");
        boolean verifiedImages =
                cn.tolim.righthand.application.core.billing.util.FrozenVideoQuoteImages.requireMatching(
                        request, authorizedImages);
        if (!verifiedImages
                        && request.getImageUrl() != null
                        && !request.getImageUrl().isBlank()
                || request.getReferenceAudios() != null
                        && !request.getReferenceAudios().isEmpty()
                || quoteHasBackgroundImageResource(request))
            throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_REFERENCE_UNAVAILABLE");
        var oldRefs = request.getResolvedReferenceVideos() == null
                ? java.util.List.<cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput>of()
                : java.util.List.copyOf(request.getResolvedReferenceVideos());
        var sourceIds = quoteSourceVideoIds(request) == null
                ? java.util.List.<Long>of()
                : java.util.List.copyOf(quoteSourceVideoIds(request));
        if (sourceIds.size() != oldRefs.size() || sourceIds.size() != new java.util.HashSet<>(sourceIds).size())
            throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_REFERENCE_UNAVAILABLE");
        for (int index = 0; index < sourceIds.size(); index++)
            requireCompleteFrozenVideoReference(sourceIds.get(index), oldRefs.get(index));
        var remainingOptions = verifiedImages
                ? cn.tolim.righthand.application.core.billing.util.FrozenVideoQuoteImages.withoutImageOptions(
                        request.getOptions())
                : request.getOptions();
        if (hasUnregisteredQuoteReference(remainingOptions, !sourceIds.isEmpty()))
            throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_REFERENCE_UNAVAILABLE");
        PreparedMediaBillingInput prepared = quotePreparer.prepareReadOnlyVideoBilling(request);
        var current = request.getResolvedReferenceVideos() == null
                ? java.util.List.<cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput>of()
                : request.getResolvedReferenceVideos();
        if (!oldRefs.equals(current))
            throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_INPUT_CHANGED");
        for (int index = 0; index < sourceIds.size(); index++)
            requireCompleteFrozenVideoReference(sourceIds.get(index), current.get(index));
        if (!sourceIds.isEmpty()) {
            var options = new java.util.LinkedHashMap<String, Object>(
                    request.getOptions() == null ? java.util.Map.of() : request.getOptions());
            cn.tolim.righthand.application.core.media.util.ReferenceVideoTiming.applyToOptions(options, current);
            request.setOptions(options);
            prepared = new PreparedMediaBillingInput(
                    prepared.modelConfig(),
                    cn.tolim.righthand.application.core.billing.util.BillingInputExtractor.fromVideoRequest(
                            request, prepared.modelConfig()));
        }
        if (verifiedImages)
            cn.tolim.righthand.application.core.billing.util.FrozenVideoQuoteImages.requireMatching(
                    request, authorizedImages);
        if (!approvedRequestDigest.equals(AssistantMediaQuoteDigest.requestDigest(request)))
            throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_INPUT_CHANGED");
        prepared.billingInput().setInputMetadataPending(false);
        QuoteProjection quote = quote(request, prepared);
        VideoQuoteView view = new VideoQuoteView();
        copy(quote, view);
        view.setNormalizedRequest(request);
        return view;
    }

    private void requireCompleteFrozenVideoReference(
            Long id, cn.tolim.righthand.application.core.media.dto.ReferenceVideoInput value) {
        if (id == null
                || id <= 0
                || value == null
                || !id.equals(value.getRecordId())
                || value.getVideoUrl() == null
                || value.getVideoUrl().isBlank()
                || value.getDurationMs() == null
                || value.getDurationMs() <= 0
                || value.getFileSizeBytes() == null
                || value.getFileSizeBytes() <= 0
                || value.getWidth() == null
                || value.getWidth() <= 0
                || value.getHeight() == null
                || value.getHeight() <= 0
                || value.getFps() == null
                || value.getFps().signum() <= 0
                || value.getFormat() == null
                || value.getFormat().isBlank())
            throw new cn.tolim.righthand.support.exception.ServiceException("OPERATION_QUOTE_REFERENCE_UNAVAILABLE");
    }

    private boolean hasUnregisteredQuoteReference(Object value, boolean ownedVideoReferences) {
        if (value instanceof java.util.Map<?, ?> map) {
            for (var entry : map.entrySet()) {
                if (ownedVideoReferences
                        && java.util.Set.of(
                                        "referenceVideos",
                                        "referenceVideoDurations",
                                        "referenceVideoSeconds",
                                        "inputVideoSeconds")
                                .contains(entry.getKey())) continue;
                String key = String.valueOf(entry.getKey()).toLowerCase(java.util.Locale.ROOT);
                if (key.contains("url")
                        || key.contains("reference")
                        || java.util.Set.of(
                                        "images",
                                        "videos",
                                        "audios",
                                        "firstframe",
                                        "lastframe",
                                        "backgroundimage",
                                        "inputimage",
                                        "inputvideo",
                                        "inputaudio")
                                .contains(key)) return true;
                if (hasUnregisteredQuoteReference(entry.getValue(), false)) return true;
            }
        } else if (value instanceof Iterable<?> items) {
            for (var item : items) if (hasUnregisteredQuoteReference(item, false)) return true;
        } else if (value instanceof String text
                && (text.startsWith("https://") || text.startsWith("http://") || text.startsWith("/profile/")))
            return true;
        return false;
    }

    private java.util.List<Long> quoteSourceVideoIds(MediaVideoGenerateRequest request) {
        return request.getReferenceVideoRecordIds();
    }

    private boolean quoteHasBackgroundImageResource(MediaVideoGenerateRequest request) {
        return false;
    }
}

package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;
import cn.tolim.righthand.application.core.billing.dto.BillingInput;
import cn.tolim.righthand.application.core.billing.model.BillingSnapshot;
import cn.tolim.righthand.application.core.billing.service.BillingFacadeService;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.billing.util.BillingInputExtractor;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.RefundStatusMapper;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.common.error.TaskSuccessValidator;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.admission.MediaSubmissionAdmissionGate;
import cn.tolim.righthand.application.core.media.admission.MediaSubmissionDeferredException;
import cn.tolim.righthand.application.core.media.admission.MediaSubmissionNotEnteredException;
import cn.tolim.righthand.application.core.media.admission.MediaTaskIntentAdmissionGate;
import cn.tolim.righthand.application.core.media.constants.AgnesConstants;
import cn.tolim.righthand.application.core.media.constants.ConfigurableAsyncMediaConstants;
import cn.tolim.righthand.application.core.media.constants.DashscopeConstants;
import cn.tolim.righthand.application.core.media.constants.KlingConstants;
import cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants;
import cn.tolim.righthand.application.core.media.constants.OpenAiCompatibleConstants;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import cn.tolim.righthand.application.core.media.constants.VolcengineConstants;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaBatchGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaBatchGenerateResponse;
import cn.tolim.righthand.application.core.media.dto.MediaBatchProgressRequest;
import cn.tolim.righthand.application.core.media.dto.MediaBatchProgressResponse;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskListItem;
import cn.tolim.righthand.application.core.media.dto.MediaTaskListRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;
import cn.tolim.righthand.application.core.media.enums.MediaBillingStatus;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.media.eta.MediaEtaRecorder;
import cn.tolim.righthand.application.core.media.eta.MediaEtaService;
import cn.tolim.righthand.application.core.media.event.MediaQueueSlotReleasedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTextStreamEvent;
import cn.tolim.righthand.application.core.media.provider.DmcH3VideoRequestBuilder;
import cn.tolim.righthand.application.core.media.provider.ImageOutputItem;
import cn.tolim.righthand.application.core.media.provider.ImageProviderClient;
import cn.tolim.righthand.application.core.media.provider.KlingVideoRequestBuilder;
import cn.tolim.righthand.application.core.media.provider.MinimaxH3VideoRequestBuilder;
import cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmissionOutcomeUnknownException;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ProviderUsageSupport;
import cn.tolim.righthand.application.core.media.provider.ReasoningContentSanitizer;
import cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy;
import cn.tolim.righthand.application.core.media.provider.TextGenerationControl;
import cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver;
import cn.tolim.righthand.application.core.media.provider.TextProviderClient;
import cn.tolim.righthand.application.core.media.provider.TextStreamCallbacks;
import cn.tolim.righthand.application.core.media.provider.VideoProviderClient;
import cn.tolim.righthand.application.core.media.provider.impl.AgnesVideo25RequestBuilder;
import cn.tolim.righthand.application.core.media.provider.impl.AgnesVideoProviderClient;
import cn.tolim.righthand.application.core.media.provider.impl.ConfigurableAsyncVideoProviderClient;
import cn.tolim.righthand.application.core.media.provider.impl.MpsVideoProviderClient;
import cn.tolim.righthand.application.core.media.provider.impl.VolcengineVideoProviderClient;
import cn.tolim.righthand.application.core.media.provider.impl.Wan3VideoRequestBuilder;
import cn.tolim.righthand.application.core.media.reconciliation.MediaSubmissionEvidenceVerdict;
import cn.tolim.righthand.application.core.media.reconciliation.MediaSubmissionReconciliationService;
import cn.tolim.righthand.application.core.media.reconciliation.ProviderSubmitReceiptApplier;
import cn.tolim.righthand.application.core.media.service.IMediaBillingService;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuotePreparer;
import cn.tolim.righthand.application.core.media.service.MediaConcurrencyLimiter;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.application.core.media.service.MediaProviderRouteHealth;
import cn.tolim.righthand.application.core.media.service.MediaTaskArchiveService;
import cn.tolim.righthand.application.core.media.service.MediaTextStreamSink;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.media.service.TaskDispatchService;
import cn.tolim.righthand.application.core.media.service.VideoInputAspectRatioNormalizer;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityValidator;
import cn.tolim.righthand.application.core.media.util.ModelInputCapabilityValidator;
import cn.tolim.righthand.application.core.media.util.ReferenceMediaRequestNormalizer;
import cn.tolim.righthand.application.core.media.util.VideoDurationProber;
import cn.tolim.righthand.application.core.model.definition.ModelParameterValidator;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaResultMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.support.ModelReferenceGuard;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.application.core.rps.service.impl.TextTaskExecutionRejectedException;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.service.IGenResultCallbackService;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceResponseMapper;
import cn.tolim.righthand.application.core.tokendance.security.TokenDancePublicMediaDownloader;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.redis.utils.RedisUtils;
import cn.tolim.righthand.communal.oss.entity.UploadResult;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.communal.satoken.LoginHelper;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class MediaGenerationServiceImpl
        implements IMediaGenerationService, MediaBillingQuotePreparer, ProviderSubmitReceiptApplier {

    private final Map<Long, TextStreamCancellationControl> activeTextStreams = new ConcurrentHashMap<>();

    private static final String DEFAULT_IMAGE_MODEL = DashscopeConstants.PROTOCOL_IMAGE;
    private static final String DEFAULT_VIDEO_MODEL = ViduConstants.PROTOCOL_VIDEO;
    private static final String DEFAULT_TEXT_MODEL = OpenAiCompatibleConstants.DEFAULT_TEXT_MODEL;
    private static final String DEFAULT_TEXT_PROTOCOL = OpenAiCompatibleConstants.PROTOCOL_TEXT;
    private static final int TEXT_STREAM_RAW_MAX_CHARS = 100_000;
    private static final int MEDIA_TASK_PROMPT_SUMMARY_CODE_POINTS = 4_000;
    private static final String TEXT_CANCEL_CHANNEL = "right-hand:media:text:cancel";
    private static final long TEXT_CANCEL_PERSISTENCE_CHECK_NANOS = TimeUnit.MILLISECONDS.toNanos(250);
    private static final int COMPENSATION_MIN_SCAN_GAP_SECONDS = 5;
    private static final int DEFAULT_COMPENSATION_BATCH_SIZE = 50;
    private static final int OSS_COMPENSATION_READY_GAP_SECONDS = 60;
    private static final long SLOW_SUBMIT_WARN_MS = 60_000L;
    private static final String STORYBOARD_VIDEO_GENERATE_BIZ_TYPE = "storyboard_video_generate";
    private static final int ORIGIN_DOWNLOAD_MAX_REDIRECTS = 3;
    private static final int MILLIS_PER_SECOND = 1000;
    private static final Set<String> AUDIO_FORMATS = Set.of("mp3", "wav", "pcm", "ogg_opus", "opus", "flac");
    private static final Set<Integer> AUDIO_SAMPLE_RATES = Set.of(8000, 16000, 22050, 24000, 32000, 44100, 48000);

    @Value("${right-hand.chat.media.batch.max-size:20}")
    private int maxBatchMediaSize;

    @Value("${right-hand.chat.media.compensation.max-retry:120}")
    private int maxCompensationRetry;

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;
    private final RightHandMediaResultMapper rightHandMediaResultMapper;

    @jakarta.annotation.Resource
    private cn.tolim.righthand.application.core.compose.service.RuntimeComposeResultArchive runtimeComposeResultArchive;

    private final IAiModelConfigService aiModelConfigService;
    private final cn.tolim.righthand.application.core.model.definition.ModelBusinessBindingService
            modelBusinessBindings;
    private final IMediaBillingService mediaBillingService;
    private final BillingFacadeService billingFacadeService;
    private final MediaSubmissionAdmissionGate mediaSubmissionAdmissionGate;
    private final MediaTaskIntentAdmissionGate mediaTaskIntentAdmissionGate;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelInvocationResolver invocationResolver;

    private final IAccountUpdateService accountUpdateService;
    private final List<ImageProviderClient> imageProviderClients;
    private final List<VideoProviderClient> videoProviderClients;
    private final List<TextProviderClient> textProviderClients;
    private final List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> audioProviderClients;
    private final ThreadPoolTaskExecutor threadPoolTaskExecutor;
    private final TransactionTemplate transactionTemplate;
    private final ModelReferenceGuard modelReferenceGuard;
    private TransactionTemplate requiresNewTxTemplate;
    private final IGenResultCallbackService genResultCallbackService;
    private final MediaConcurrencyLimiter concurrencyLimiter;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.heart.HeartOrchestrationService heartOrchestrationService;

    @jakarta.annotation.Resource
    private MediaProviderRouteHealth providerRouteHealth;

    private final TaskDispatchService taskDispatchService;
    private final TaskCompletionService taskCompletionService;
    private final MediaSubmissionReconciliationService mediaSubmissionReconciliationService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final cn.tolim.righthand.application.core.compose.service.ComposeCompletionService composeCompletionService;
    private final MediaTaskArchiveService mediaTaskArchiveService;
    private final cn.tolim.righthand.application.core.modelhealth.service.ModelHealthRecorder modelHealthRecorder;
    private final VideoInputAspectRatioNormalizer videoInputAspectRatioNormalizer;
    private final KlingSubmissionFailureRecorder klingSubmissionFailureRecorder;
    private final cn.tolim.righthand.application.core.media.service.ModelOutboundResourcePreparer
            modelOutboundResourcePreparer;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.media.service.ModelResourceUrlSigner modelResourceUrlSigner;

    private final IExtractBillingService extractBillingService;

    @org.springframework.beans.factory.annotation.Autowired
    private MediaEtaService mediaEtaService;

    @org.springframework.beans.factory.annotation.Autowired
    private MediaEtaRecorder mediaEtaRecorder;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.redisson.api.RedissonClient redissonClient;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.media.resolver.ReferenceVideoRecordResolver
            referenceVideoRecordResolver;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.tokendance.credential.TokenDanceCredentialStore
            tokenDanceCredentialStore;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.voice.service.VoiceReferenceSampleService voiceReferenceSampleService;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.media.service.VerifiedMediaInputService verifiedMediaInputService;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskCancelFlagManager taskCancelFlagManager;

    @PostConstruct
    void clampMaxCompensationRetry() {
        if (maxCompensationRetry < 1) {
            log.warn("right-hand.chat.media.compensation.max-retry={} is invalid, using 120", maxCompensationRetry);
            maxCompensationRetry = 120;
        }
        this.requiresNewTxTemplate = new TransactionTemplate(transactionTemplate.getTransactionManager());
        this.requiresNewTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        RedisUtils.subscribe(TEXT_CANCEL_CHANNEL, Long.class, this::cancelLocalTextStream);
    }

    @Override
    public PreparedMediaBillingInput prepareImageBilling(MediaImageGenerateRequest request) {
        return prepareImageBilling(request, false);
    }

    @Override
    public PreparedMediaBillingInput prepareTrustedImageBilling(MediaImageGenerateRequest request) {
        return prepareImageBilling(request, true);
    }

    @Override
    public PreparedMediaBillingInput prepareImageBilling(
            MediaImageGenerateRequest request, AiModelConfigVo testedModel) {
        return prepareImageBilling(request, false, Objects.requireNonNull(testedModel));
    }

    private PreparedMediaBillingInput prepareImageBilling(MediaImageGenerateRequest request, boolean verifyMetadata) {
        return prepareImageBilling(request, verifyMetadata, null);
    }

    private PreparedMediaBillingInput prepareImageBilling(
            MediaImageGenerateRequest request, boolean verifyMetadata, AiModelConfigVo testedModel) {
        if (request == null) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.50"));
        }
        AiModelConfigVo modelConfig = testedModel != null
                ? testedModel
                : invocationResolver.select(
                        resolveModel(
                                request.getModelName(),
                                MediaType.IMAGE,
                                request.getBusinessFuncCode(),
                                request.getCapabilityCode(),
                                request.getUserId()),
                        request.getCapabilityCode());
        validateAndNormalizeProtectedImageEdit(request, modelConfig, verifyMetadata);
        normalizeWholeImageEditSize(request, modelConfig, verifyMetadata);
        invocationResolver.normalize(modelConfig, request);
        validatePromptForModel(modelConfig, request.getPrompt());
        ModelCapabilityValidator.validatePrompt(modelConfig, request.getPrompt());
        ImageProviderClient imageClient = resolveImageClient(request.getModelName(), modelConfig);
        ModelInputCapabilityValidator.validateRawImageInputs(modelConfig, request);
        ReferenceMediaRequestNormalizer.normalize(
                modelConfig, request, imageClient.fallbackMaxReferenceImages(modelConfig));
        ModelInputCapabilityValidator.normalizeAndValidateImage(modelConfig, request);
        if (verifyMetadata) verifiedMediaInputService.image(modelConfig, request);
        validateMinReferenceImages(modelConfig, countImageRequestReferenceImages(request));
        ModelCapabilityValidator.normalizeImageAspectRatio(modelConfig, request);
        ModelCapabilityValidator.validateImage(modelConfig, request);
        requirePureMediaValidation(() -> imageClient.validateRequest(modelConfig, request));
        if (cn.tolim.righthand.application.core.media.security.PromptConfidentialityPolicy.requiresMediaProtection(
                request)) {
            var protectedImage =
                    cn.tolim.righthand.application.core.media.security.PromptConfidentialityPolicy.validationCopy(
                            request);
            validatePromptForModel(modelConfig, protectedImage.getPrompt());
            ModelCapabilityValidator.validatePrompt(modelConfig, protectedImage.getPrompt());
            requirePureMediaValidation(() -> imageClient.validateRequest(modelConfig, protectedImage));
        }
        BillingInput billingInput = BillingInputExtractor.fromImageRequest(
                request, modelConfig.getModelCode(), modelConfig.getMaxOutputCount(), modelConfig);
        billingInput.setInputMetadataPending(!verifyMetadata && hasUnverifiedImageInputs(request));
        return new PreparedMediaBillingInput(modelConfig, billingInput);
    }

    @Override
    public PreparedMediaBillingInput preparePlannedImageBilling(MediaImageGenerateRequest request) {
        if (request == null) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.50"));
        }
        AiModelConfigVo modelConfig = invocationResolver.select(
                resolveModel(
                        request.getModelName(),
                        MediaType.IMAGE,
                        request.getBusinessFuncCode(),
                        request.getCapabilityCode(),
                        request.getUserId()),
                request.getCapabilityCode());
        validateAndNormalizeProtectedImageEdit(request, modelConfig, false);
        normalizeWholeImageEditSize(request, modelConfig, false);
        invocationResolver.normalizePlannedPrompt(modelConfig, request);
        ImageProviderClient imageClient = resolveImageClient(request.getModelName(), modelConfig);
        ModelInputCapabilityValidator.validateRawImageInputs(modelConfig, request);
        ReferenceMediaRequestNormalizer.normalize(
                modelConfig, request, imageClient.fallbackMaxReferenceImages(modelConfig));
        ModelInputCapabilityValidator.normalizeAndValidatePlannedImage(modelConfig, request);
        ModelCapabilityValidator.normalizeImageAspectRatio(modelConfig, request);
        ModelCapabilityValidator.validateImage(modelConfig, request);
        requirePureMediaValidation(() -> imageClient.validateRequest(modelConfig, request, true));
        BillingInput billingInput = BillingInputExtractor.fromImageRequest(
                request, modelConfig.getModelCode(), modelConfig.getMaxOutputCount(), modelConfig);
        billingInput.setInputMetadataPending(hasUnverifiedImageInputs(request));
        return new PreparedMediaBillingInput(modelConfig, billingInput);
    }

    @Override
    public PreparedMediaBillingInput prepareVideoBilling(MediaVideoGenerateRequest request) {
        return prepareVideoBilling(request, false, true);
    }

    @Override
    public PreparedMediaBillingInput prepareReadOnlyVideoBilling(MediaVideoGenerateRequest request) {
        return prepareVideoBilling(request, false, false);
    }

    @Override
    public PreparedMediaBillingInput prepareTrustedVideoBilling(MediaVideoGenerateRequest request) {
        return prepareVideoBilling(request, true, true);
    }

    @Override
    public PreparedMediaBillingInput prepareReadOnlyVideoBilling(
            MediaVideoGenerateRequest request, AiModelConfigVo testedModel) {
        return prepareVideoBilling(request, false, false, Objects.requireNonNull(testedModel));
    }

    private PreparedMediaBillingInput prepareVideoBilling(
            MediaVideoGenerateRequest request, boolean verifyMetadata, boolean allowQuoteProbe) {
        return prepareVideoBilling(request, verifyMetadata, allowQuoteProbe, null);
    }

    private PreparedMediaBillingInput prepareVideoBilling(
            MediaVideoGenerateRequest request,
            boolean verifyMetadata,
            boolean allowQuoteProbe,
            AiModelConfigVo testedModel) {
        if (request == null) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.50"));
        }
        AiModelConfigVo modelConfig = testedModel != null
                ? testedModel
                : invocationResolver.select(
                        resolveModel(request.getModelName(), MediaType.VIDEO, request.getUserId()),
                        request.getCapabilityCode());
        cn.tolim.righthand.application.core.media.provider.VideoProviderConfigurationValidator.validate(modelConfig);
        invocationResolver.normalize(modelConfig, request);
        validatePromptForModel(modelConfig, request.getPrompt());
        ModelCapabilityValidator.validatePrompt(modelConfig, request.getPrompt());
        VideoProviderClient videoClient = resolveVideoClient(request.getModelName(), modelConfig);
        requirePureMediaValidation(() -> AgnesVideoProviderClient.validateLegacyReferenceInputs(modelConfig, request));
        boolean providerNeedsVerifiedMetadata = videoClient.requiresVerifiedMetadataForQuote();
        resolveReferenceVideoRecords(request, verifyMetadata || (allowQuoteProbe && providerNeedsVerifiedMetadata));
        if (!verifyMetadata
                && !allowQuoteProbe
                && providerNeedsVerifiedMetadata
                && !videoClient.hasTrustedMetadataForQuote(request)) {
            cn.tolim.righthand.support.result.ApiErrorDetails details =
                    new cn.tolim.righthand.support.result.ApiErrorDetails();
            details.setErrorCode("CANVAS_QUOTE_REFERENCE_METADATA_UNAVAILABLE");
            details.setField("references");
            details.setReason(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.59"));
            details.setRetryable(true);
            java.util.Set<Long> resourceIds = request.getReferenceVideoResourceIds() == null
                    ? java.util.Set.of()
                    : new java.util.HashSet<>(request.getReferenceVideoResourceIds());
            details.setResourceIds(request.getResolvedReferenceVideos().stream()
                    .filter(input -> resourceIds.contains(input.getRecordId()))
                    .filter(input -> input.getDurationMs() == null
                            || input.getDurationMs() <= 0
                            || input.getWidth() == null
                            || input.getWidth() <= 0
                            || input.getHeight() == null
                            || input.getHeight() <= 0
                            || input.getFileSizeBytes() == null
                            || input.getFileSizeBytes() <= 0
                            || input.getFps() == null
                            || input.getFps().signum() <= 0
                            || input.getFormat() == null
                            || input.getFormat().isBlank())
                    .map(input -> Long.toString(input.getRecordId()))
                    .distinct()
                    .toList());
            throw new ServiceException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.1"),
                            422)
                    .setClientErrorData(details)
                    .setDetailMessage(MediaPreparationErrorCode.QUOTE_UNAVAILABLE.name());
        }
        requirePureMediaValidation(() -> validateVideoProviderContract(modelConfig, request));
        ModelInputCapabilityValidator.validateRawVideoInputs(modelConfig, request);
        requirePureMediaValidation(() -> Wan3VideoRequestBuilder.validateRawInputs(modelConfig, request));
        requirePureMediaValidation(() -> AgnesVideo25RequestBuilder.validateRawInputs(modelConfig, request));
        resolveVideoRegenerationSource(videoClient, modelConfig, request);
        requirePureMediaValidation(() -> videoClient.normalizeRequest(modelConfig, request));
        ReferenceMediaRequestNormalizer.normalize(
                modelConfig,
                request,
                videoClient.fallbackMaxReferenceImages(modelConfig),
                videoClient.fallbackMaxReferenceVideos(modelConfig));
        requirePureMediaValidation(() -> validateVideoRequestReferenceInputs(modelConfig, request));
        if (ModelCapabilityResolver.isVideoAspectRatioFollowInput(modelConfig)
                && StrUtil.isBlank(request.getAspectRatio())) {
            request.setAspectRatio(ModelCapabilityResolver.resolveVideoAspectRatio(modelConfig, null));
        }
        ModelCapabilityValidator.normalizeVideoAspectRatio(modelConfig, request);
        Map<String, Object> previousOptions = request.getOptions();
        Boolean previousAudio = request.getAudio();
        ModelCapabilityValidator.normalizeAndValidateVideoAudio(modelConfig, request);
        if (!Objects.equals(previousAudio, request.getAudio())
                || !Objects.equals(previousOptions, request.getOptions())) {
            invocationResolver.normalize(modelConfig, request);
        }
        if (!isLipSyncRequest(modelConfig, request)) {
            ModelCapabilityValidator.validateVideo(
                    modelConfig, request.getDurationSeconds(), request.getAspectRatio(), request.getOptions());
        }
        ModelInputCapabilityValidator.validateVideoQuote(modelConfig, request, false);
        if (verifyMetadata) verifiedMediaInputService.video(modelConfig, request);
        else verifiedMediaInputService.validateVideoQuoteImages(modelConfig, request);
        ModelCapabilityValidator.normalizeAndValidateReferenceAudios(modelConfig, request);
        if (verifyMetadata) ModelInputCapabilityValidator.validateVideo(modelConfig, request);
        else ModelInputCapabilityValidator.validateVideoQuote(modelConfig, request, false);
        if (verifyMetadata) invocationResolver.validateVerifiedMaterials(modelConfig, request);
        requirePureMediaValidation(() -> validateVideoProviderContract(modelConfig, request));
        requirePureMediaValidation(() -> videoClient.validateRequest(modelConfig, request));
        if (cn.tolim.righthand.application.core.media.security.PromptConfidentialityPolicy.requiresMediaProtection(
                request)) {
            var protectedVideo =
                    cn.tolim.righthand.application.core.media.security.PromptConfidentialityPolicy.validationCopy(
                            request);
            validatePromptForModel(modelConfig, protectedVideo.getPrompt());
            ModelCapabilityValidator.validatePrompt(modelConfig, protectedVideo.getPrompt());
            requirePureMediaValidation(() -> videoClient.validateRequest(modelConfig, protectedVideo));
        }
        BillingInput input = BillingInputExtractor.fromVideoRequest(request, modelConfig);
        input.setInputMetadataPending(!verifyMetadata);
        return new PreparedMediaBillingInput(modelConfig, input);
    }

    @Override
    public PreparedMediaBillingInput preparePlannedVideoBilling(MediaVideoGenerateRequest request) {
        if (request == null) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.50"));
        }
        AiModelConfigVo modelConfig = invocationResolver.select(
                resolveModel(request.getModelName(), MediaType.VIDEO, request.getUserId()),
                request.getCapabilityCode());
        cn.tolim.righthand.application.core.media.provider.VideoProviderConfigurationValidator.validate(modelConfig);
        invocationResolver.normalizePlannedPrompt(modelConfig, request);
        VideoProviderClient videoClient = resolveVideoClient(request.getModelName(), modelConfig);
        resolveReferenceVideoRecords(request, videoClient.requiresVerifiedMetadataForQuote());
        requirePureMediaValidation(() -> validateVideoProviderContract(modelConfig, request, true));
        ModelInputCapabilityValidator.validateRawVideoInputs(modelConfig, request);
        requirePureMediaValidation(() -> Wan3VideoRequestBuilder.validateRawInputs(modelConfig, request));
        requirePureMediaValidation(() -> AgnesVideo25RequestBuilder.validateRawInputs(modelConfig, request));
        resolveVideoRegenerationSource(videoClient, modelConfig, request);
        requirePureMediaValidation(() -> videoClient.normalizeRequest(modelConfig, request));
        ReferenceMediaRequestNormalizer.normalize(
                modelConfig,
                request,
                videoClient.fallbackMaxReferenceImages(modelConfig),
                videoClient.fallbackMaxReferenceVideos(modelConfig));
        requirePureMediaValidation(() -> validateVideoRequestReferenceInputs(modelConfig, request));
        if (ModelCapabilityResolver.isVideoAspectRatioFollowInput(modelConfig)
                && StrUtil.isBlank(request.getAspectRatio())) {
            request.setAspectRatio(ModelCapabilityResolver.resolveVideoAspectRatio(modelConfig, null));
        }
        ModelCapabilityValidator.normalizeVideoAspectRatio(modelConfig, request);
        if (!isLipSyncRequest(modelConfig, request)) {
            ModelCapabilityValidator.validateVideo(
                    modelConfig, request.getDurationSeconds(), request.getAspectRatio(), request.getOptions());
        }
        ModelCapabilityValidator.normalizeAndValidateVideoAudio(modelConfig, request);
        ModelCapabilityValidator.normalizeAndValidateReferenceAudios(modelConfig, request);
        ModelInputCapabilityValidator.validateVideoQuote(modelConfig, request, true);
        requirePureMediaValidation(() -> validateVideoProviderContract(modelConfig, request, true));
        requirePureMediaValidation(() -> videoClient.validateRequest(modelConfig, request, true));
        BillingInput input = BillingInputExtractor.fromVideoRequest(request, modelConfig);
        input.setInputMetadataPending(true);
        return new PreparedMediaBillingInput(modelConfig, input);
    }

    private void resolveReferenceVideoRecords(MediaVideoGenerateRequest request, boolean allowProbe) {
        if (CollectionUtil.isNotEmpty(request.sourceVideoIds())) {
            Long userId = request.getUserId() != null ? request.getUserId() : getCurrentUserIdSafe();
            referenceVideoRecordResolver.resolveAndApply(request, userId, allowProbe);
        } else {
            request.setResolvedReferenceVideos(Collections.emptyList());
        }
        if (request.getBackgroundImageResourceId() != null) {
            Long userId = request.getUserId() != null ? request.getUserId() : getCurrentUserIdSafe();
            referenceVideoRecordResolver.resolveBackgroundImage(request, userId);
        }
    }

    @Override
    public PreparedMediaBillingInput prepareTextBilling(MediaTextGenerateRequest request) {
        return prepareTextBilling(request, false);
    }

    @Override
    public PreparedMediaBillingInput prepareTrustedTextBilling(MediaTextGenerateRequest request) {
        return prepareTextBilling(request, true);
    }

    private PreparedMediaBillingInput prepareTextBilling(MediaTextGenerateRequest request, boolean verifyMetadata) {
        restoreTextTurnContext(request);
        TextGenerationControl.normalize(request, false);
        validateTextRequest(request);
        AiModelConfigVo modelConfig = invocationResolver.select(resolveTextModel(request), request.getCapabilityCode());
        invocationResolver.normalize(modelConfig, request);
        prepareOpenAiBackgroundContext(
                modelConfig, request, request.getUserId() != null ? request.getUserId() : getCurrentUserIdSafe());
        if (verifyMetadata) verifiedMediaInputService.text(modelConfig, request);
        verifiedMediaInputService.normalizeText(modelConfig, request, verifyMetadata);
        TextOutputLimitResolver.normalize(request, modelConfig, verifyMetadata);
        requirePureMediaValidation(() -> {
            TextProviderClient textClient = resolveTextClient(request.getModelName(), modelConfig);
            textClient.validateNativeNonStream(request);
            textClient.validateRequest(modelConfig, request);
        });
        BillingInput input = BillingInputExtractor.fromTextRequest(request, modelConfig);
        input.setInputMetadataPending(!verifyMetadata
                && request.getMessages() != null
                && request.getMessages().stream()
                        .anyMatch(message -> message != null
                                && message.getParts() != null
                                && message.getParts().stream()
                                        .anyMatch(part -> part != null && !"text".equalsIgnoreCase(part.getType()))));
        return new PreparedMediaBillingInput(modelConfig, input);
    }

    private void prepareOpenAiBackgroundContext(AiModelConfigVo config, MediaTextGenerateRequest request, Long userId) {
        var options = request.getOptions();
        if (options == null
                || !cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.isOfficialRoute(config))
            return;
        Object raw = options.get("openai_previous_task_id");
        Map<?, ?> window = options.get("background_options") instanceof Map<?, ?> values ? values : Map.of();
        Object continuation = window.get("continuation_id");
        if (continuation != null) {
            if (userId == null
                    || userId <= 0
                    || !(continuation instanceof String value)
                    || !value.matches("[A-Za-z0-9_-]{1,64}")) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.2"));
            }
            request.setOpenAiContinuationKey(
                    cn.hutool.crypto.digest.DigestUtil.sha256Hex(userId + ":" + config.getId() + ":" + value));
        }
        if (raw == null) return;
        String id = String.valueOf(raw);
        if (!id.matches("[1-9][0-9]{0,18}")
                || userId == null
                || userId <= 0
                || !cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.backgroundRequested(
                        options)
                || Boolean.TRUE.equals(request.getStream())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.3"));
        }
        Long previousTaskId;
        try {
            previousTaskId = Long.valueOf(id);
        } catch (NumberFormatException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.3"));
        }
        RightHandMediaTask previous = rightHandMediaTaskMapper.selectOne(new LambdaQueryWrapper<RightHandMediaTask>()
                .eq(RightHandMediaTask::getId, previousTaskId)
                .eq(RightHandMediaTask::getUserId, userId)
                .eq(RightHandMediaTask::getMediaType, MediaType.TEXT.name()));
        if (previous == null
                || !MediaTaskStatus.SUCCEEDED.name().equals(previous.getStatus())
                || !Objects.equals(request.getProjectId(), previous.getProjectId())
                || !config.getModelCode().equals(previous.getModelName())
                || !config.getProtocol().equals(previous.getProtocol())
                || !cn.tolim.righthand.application.core.model.definition.ModelTaskRouteSnapshot.supports(
                        previous.getProviderRouteSnapshotJson())
                || previous.getProviderTaskId() == null
                || !previous.getProviderTaskId().matches("resp_[A-Za-z0-9_-]{1,200}")) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.4"));
        }
        var route = com.alibaba.fastjson2.JSON.parseObject(previous.getProviderRouteSnapshotJson());
        if (!Objects.equals(config.getProviderId(), route.getLong("providerId"))
                || !Objects.equals(config.getBaseUrl(), route.getString("baseUrl"))
                || !Objects.equals(config.getRealModelCode(), route.getString("realModelCode"))
                || !Objects.equals(
                        config.getDedicatedConnectionRevision(), route.getLong("dedicatedConnectionRevision"))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.5"));
        }
        var original = com.alibaba.fastjson2.JSON.parseObject(previous.getRequestJson());
        var priorOptions = original == null ? null : original.getJSONObject("options");
        Map<?, ?> priorWindow = priorOptions == null || priorOptions.getJSONObject("background_options") == null
                ? Map.of()
                : priorOptions.getJSONObject("background_options");
        if (priorOptions == null
                || !Boolean.TRUE.equals(priorOptions.getBoolean("background"))
                || !Objects.equals(window.get("continuation_id"), priorWindow.get("continuation_id"))
                || !Objects.equals(
                        window.containsKey("completion_window") ? window.get("completion_window") : "soonest",
                        priorWindow.containsKey("completion_window") ? priorWindow.get("completion_window") : "soonest")
                || !Objects.equals(
                        options.getOrDefault("service_tier", "default"),
                        priorOptions.getOrDefault("service_tier", "default"))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.6"));
        }
        var snapshot = com.alibaba.fastjson2.JSON.parseObject(previous.getBillingSnapshotJson());
        Integer priorInput = snapshot == null ? null : snapshot.getInteger("actualInputTokens");
        Integer priorOutput = snapshot == null ? null : snapshot.getInteger("actualOutputTokens");
        if (priorInput == null
                || priorOutput == null
                || priorInput < 0
                || priorOutput < 0
                || (long) priorInput + priorOutput > 922000L) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.7"));
        }
        request.setOpenAiPriorContextTokens(priorInput + priorOutput);
        request.setOpenAiOwnedPreviousResponseId(previous.getProviderTaskId());
    }

    @Override
    public PreparedMediaBillingInput prepareAudioBilling(MediaAudioGenerateRequest request) {
        return prepareAudioBilling(request, false);
    }

    @Override
    public PreparedMediaBillingInput prepareTrustedAudioBilling(MediaAudioGenerateRequest request) {
        return prepareAudioBilling(request, true);
    }

    private PreparedMediaBillingInput prepareAudioBilling(MediaAudioGenerateRequest request, boolean verifyMetadata) {
        if (Objects.isNull(request)) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.60"));
        }
        AiModelConfigVo modelConfig = invocationResolver.select(
                resolveModel(request.getModelName(), MediaType.AUDIO, request.getUserId()),
                request.getCapabilityCode());
        invocationResolver.normalize(modelConfig, request);
        cn.tolim.righthand.application.core.media.provider.AudioProviderClient audioClient =
                resolveAudioClient(request.getModelName(), modelConfig);
        boolean structuredAudio = audioClient.usesStructuredInput()
                || cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioContractRegistry
                        .hasExplicitOperation(modelConfig);
        requirePureMediaValidation(() -> audioClient.validate(modelConfig, request, verifyMetadata));
        boolean optimizePreview = "tokendance".equalsIgnoreCase(modelConfig.getProviderCode())
                && "tokendance:openai:chat-completions".equals(modelConfig.getProtocol())
                && "mimo-v2.5-tts-voicedesign".equals(modelConfig.getRealModelCode())
                && request.getOptions() != null
                && Boolean.TRUE.equals(request.getOptions().get("optimizeTextPreview"));
        if (StringUtils.isBlank(request.getTtsText()) && !optimizePreview && !structuredAudio)
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.60"));
        if ("tokendance".equalsIgnoreCase(modelConfig.getProviderCode())
                && "tokendance:openai:chat-completions".equals(modelConfig.getProtocol())
                && "pcm16".equalsIgnoreCase(request.getAudioFormat())) request.setAudioFormat("pcm");
        // Heart audio is driven by the raw Heart parameterSchema (text/voice_setting/...), not the
        // legacy top-level voiceCode field. Do not reject those requests for the legacy voice rule.
        boolean heartAudio = cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes.isHeart(
                modelConfig.getInvocationMode());
        if (StringUtils.isBlank(request.getVoiceCode())
                && !heartAudio
                && cn.tolim.righthand.application.core.media.util.AudioModelCapabilityValidator.requiresVoice(
                        modelConfig)) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.3"));
        }
        if (!structuredAudio) {
            validateAudioParameters(request);
            ModelCapabilityValidator.validatePrompt(modelConfig, request.getTtsText());
        }
        voiceReferenceSampleService.prepare(modelConfig, request, verifyMetadata);
        if (verifyMetadata) verifiedMediaInputService.configured(modelConfig, request);
        cn.tolim.righthand.application.core.media.util.AudioModelCapabilityValidator.validate(modelConfig, request);
        if (request.getExpectedModelConfigurationHash() != null
                && !request.getExpectedModelConfigurationHash()
                        .equals(cn.tolim.righthand.application.core.model.ModelConfigurationFingerprint.of(
                                modelConfig))) {
            throw MediaPreparationErrorCode.QUOTE_SNAPSHOT_INVALID.reject(
                    Messages.get("error.application_core.voice.service.voice_workbench_service.3"));
        }
        requirePureMediaValidation(
                () -> cn.tolim.righthand.application.core.tokendance.provider.audio.TokenDanceAudioPayloads.validate(
                        modelConfig, request));
        return new PreparedMediaBillingInput(modelConfig, BillingInputExtractor.fromAudioRequest(request));
    }

    @Override
    public MediaTaskResponse generateImage(MediaImageGenerateRequest request) {
        return createImageTask(request, false);
    }

    @Override
    public MediaTaskResponse submitImage(MediaImageGenerateRequest request) {
        return createImageTask(request, true);
    }

    private MediaTaskResponse createImageTask(MediaImageGenerateRequest request, boolean deferred) {
        Long effectiveUserId = request.getUserId() != null ? request.getUserId() : getCurrentUserIdSafe();
        PreparedMediaBillingInput preparedBilling;
        try {
            preparedBilling = prepareImageBilling(request, true);
        } catch (RuntimeException rejected) {
            throw notEntered(request.getBillingBudgetContext(), "MEDIA_IMAGE_PRETASK_REJECTED", rejected);
        }
        AiModelConfigVo modelConfig = preparedBilling.modelConfig();
        String requestJson = MediaTaskPayloadSanitizer.serializeRequest(request);
        String requestHash = buildRequestHash(MediaType.IMAGE.name(), request, effectiveUserId);
        RightHandMediaTask existing = StrUtil.isNotBlank(request.getCallId())
                ? findTaskByIdempotencyKey(request.getCallId())
                : findRecentTaskByHash(requestHash);
        if (existing != null) {
            assertExistingTaskIntent(existing, request.getBillingBudgetContext());
            validateMediaIdempotencyWinner(
                    existing,
                    request.getCallId(),
                    requestHash,
                    effectiveUserId,
                    request.getBizTaskId(),
                    request.getBizTaskType(),
                    MediaType.IMAGE,
                    modelConfig.getModelCode());
            assertExistingTaskIntent(existing, request.getBillingBudgetContext());
            repairExistingIfOssMissing(existing);
            return toResponse(existing);
        }
        Long intendedTaskId = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        String executionPermit = !deferred
                ? concurrencyLimiter.reserve(
                        intendedTaskId,
                        effectiveUserId,
                        modelConfig.getModelCode(),
                        modelConfig.getOfficialRelayProviderId())
                : null;
        boolean canRun = executionPermit != null;

        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(intendedTaskId);
        task.setExecutionPermitToken(executionPermit);
        task.setUserId(effectiveUserId);
        task.setProjectId(request.getProjectId());
        task.setEpisodeId(request.getEpisodeId());
        task.setMediaType(MediaType.IMAGE.name());
        ImageProviderClient client;
        try {
            client = resolveImageClient(request.getModelName(), modelConfig);
        } catch (RuntimeException rejected) {
            concurrencyLimiter.abortReservation(executionPermit);
            throw notEntered(request.getBillingBudgetContext(), "MEDIA_IMAGE_ROUTE_REJECTED", rejected);
        }
        task.setProtocol(client.protocol());
        task.setModelName(modelConfig.getModelCode());
        captureProviderRoute(task, modelConfig);
        task.setPrompt(summarizeImagePromptForTask(request));
        task.setRequestHash(requestHash);
        task.setIdempotencyKey(StrUtil.blankToDefault(request.getCallId(), null));
        task.setRequestJson(requestJson);
        task.setStatus(canRun ? MediaTaskStatus.PENDING.name() : MediaTaskStatus.QUEUED.name());
        task.setBillingStatus(MediaBillingStatus.INIT.name());
        task.setRetryCount(0);
        task.setCallbackRecordId(request.getRecordId());
        task.setCallbackCategory(request.getCategory());
        task.setBizTaskId(request.getBizTaskId());
        task.setBizTaskType(request.getBizTaskType());
        fillCreateInfo(task);
        try {
            requiresNewTxTemplate.executeWithoutResult(s -> {
                modelReferenceGuard.assertInvocationCurrent(modelConfig.getId(), modelConfig.getConfigVersion());
                rightHandMediaTaskMapper.insert(task);
                mediaTaskIntentAdmissionGate.claimNewBeforeCommit(task, request.getBillingBudgetContext());
                billingFacadeService.prepareBilling(task, modelConfig, preparedBilling.billingInput());
                updateTaskWithPayloadArchive(task);
            });
        } catch (DuplicateKeyException duplicate) {
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            RightHandMediaTask winner = findTaskByIdempotencyKey(request.getCallId());
            if (winner != null) {
                validateMediaIdempotencyWinner(
                        winner,
                        request.getCallId(),
                        requestHash,
                        effectiveUserId,
                        request.getBizTaskId(),
                        request.getBizTaskType(),
                        MediaType.IMAGE,
                        modelConfig.getModelCode());
                repairExistingIfOssMissing(winner);
                return toResponse(winner);
            }
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
        } catch (Exception freezeEx) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.1", task.getId()),
                    freezeEx);
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            refundFrozenIfNeeded(task, "图片预冻结失败退回");
            throw freezeEx;
        }
        if (deferred) {
            dispatchDeferredTask(task.getId());
            return toResponse(task);
        }
        if (!canRun) {
            return toResponse(task);
        }
        doSubmitToProvider(task);
        return toResponse(task);
    }

    @Override
    public MediaTaskResponse generateVideo(MediaVideoGenerateRequest request) {
        return createVideoTask(request, false);
    }

    @Override
    public MediaTaskResponse submitVideo(MediaVideoGenerateRequest request) {
        return createVideoTask(request, true);
    }

    private MediaTaskResponse createVideoTask(MediaVideoGenerateRequest request, boolean deferred) {
        Long effectiveUserId = request.getUserId() != null ? request.getUserId() : getCurrentUserIdSafe();
        PreparedMediaBillingInput preparedBilling;
        try {
            preparedBilling = prepareVideoBilling(request, true, true);
        } catch (RuntimeException rejected) {
            throw notEntered(request.getBillingBudgetContext(), "MEDIA_VIDEO_PRETASK_REJECTED", rejected);
        }
        AiModelConfigVo modelConfig = preparedBilling.modelConfig();
        String requestJson = MediaTaskPayloadSanitizer.serializeRequest(request);
        String requestHash = buildRequestHash(MediaType.VIDEO.name(), request, effectiveUserId);
        RightHandMediaTask existing = StrUtil.isNotBlank(request.getCallId())
                ? findTaskByIdempotencyKey(request.getCallId())
                : findRecentTaskByHash(requestHash);
        if (existing != null) {
            assertExistingTaskIntent(existing, request.getBillingBudgetContext());
            validateMediaIdempotencyWinner(
                    existing,
                    request.getCallId(),
                    requestHash,
                    effectiveUserId,
                    request.getBizTaskId(),
                    request.getBizTaskType(),
                    MediaType.VIDEO,
                    modelConfig.getModelCode());
            assertExistingTaskIntent(existing, request.getBillingBudgetContext());
            repairExistingIfOssMissing(existing);
            return toResponse(existing);
        }
        Long intendedTaskId = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        String executionPermit = !deferred
                ? concurrencyLimiter.reserve(
                        intendedTaskId,
                        effectiveUserId,
                        modelConfig.getModelCode(),
                        modelConfig.getOfficialRelayProviderId())
                : null;
        boolean canRun = executionPermit != null;

        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(intendedTaskId);
        task.setExecutionPermitToken(executionPermit);
        task.setUserId(effectiveUserId);
        task.setProjectId(request.getProjectId());
        task.setEpisodeId(request.getEpisodeId());
        task.setMediaType(MediaType.VIDEO.name());
        VideoProviderClient client;
        try {
            client = resolveVideoClient(request.getModelName(), modelConfig);
        } catch (RuntimeException rejected) {
            concurrencyLimiter.abortReservation(executionPermit);
            throw notEntered(request.getBillingBudgetContext(), "MEDIA_VIDEO_ROUTE_REJECTED", rejected);
        }
        task.setProtocol(client.protocol());
        task.setModelName(modelConfig.getModelCode());
        captureProviderRoute(task, modelConfig);
        task.setPrompt(summarizeVideoPromptForTask(request));
        task.setRequestHash(requestHash);
        task.setIdempotencyKey(StrUtil.blankToDefault(request.getCallId(), null));
        task.setRequestJson(requestJson);
        task.setStatus(canRun ? MediaTaskStatus.PENDING.name() : MediaTaskStatus.QUEUED.name());
        task.setBillingStatus(MediaBillingStatus.INIT.name());
        task.setRetryCount(0);
        task.setCallbackRecordId(request.getRecordId());
        task.setCallbackCategory(request.getCategory());
        task.setBizTaskId(request.getBizTaskId());
        task.setBizTaskType(request.getBizTaskType());
        task.setParentTaskId(request.getParentTaskId());
        fillCreateInfo(task);
        try {
            requiresNewTxTemplate.executeWithoutResult(s -> {
                modelReferenceGuard.assertInvocationCurrent(modelConfig.getId(), modelConfig.getConfigVersion());
                rightHandMediaTaskMapper.insert(task);
                mediaTaskIntentAdmissionGate.claimNewBeforeCommit(task, request.getBillingBudgetContext());
                billingFacadeService.prepareBilling(task, modelConfig, preparedBilling.billingInput());
                updateTaskWithPayloadArchive(task);
            });
        } catch (DuplicateKeyException duplicate) {
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            RightHandMediaTask winner = findTaskByIdempotencyKey(request.getCallId());
            if (winner != null) {
                validateMediaIdempotencyWinner(
                        winner,
                        request.getCallId(),
                        requestHash,
                        effectiveUserId,
                        request.getBizTaskId(),
                        request.getBizTaskType(),
                        MediaType.VIDEO,
                        modelConfig.getModelCode());
                repairExistingIfOssMissing(winner);
                return toResponse(winner);
            }
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
        } catch (Exception freezeEx) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.2", task.getId()),
                    freezeEx);
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            refundFrozenIfNeeded(task, "视频预冻结失败退回");
            throw freezeEx;
        }
        if (deferred) {
            dispatchDeferredTask(task.getId());
            return toResponse(task);
        }
        if (!canRun) {
            return toResponse(task);
        }
        doSubmitToProvider(task);
        return toResponse(task);
    }

    @Override
    public MediaTaskResponse generateAudio(
            cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest request) {
        return generateAudioTask(request, null);
    }

    @Override
    public MediaTaskResponse generateOperatorAudio(MediaAudioGenerateRequest request, Long adminId) {
        if (adminId == null || adminId <= 0 || request == null)
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.9"));
        request.setUserId(-adminId);
        request.setProjectId(null);
        request.setEpisodeId(null);
        request.setRecordId(null);
        request.setCategory(null);
        request.setParentTaskId(null);
        request.setBizTaskId(null);
        request.setBizTaskType(
                "official_audio".equals(request.getBizTaskType()) ? "operator_official_audio" : "operator_voice");
        request.setPreviewMode(false);
        return generateAudioTask(request, adminId);
    }

    private MediaTaskResponse generateAudioTask(MediaAudioGenerateRequest request, Long operatorAdminId) {
        PreparedMediaBillingInput preparedBilling;
        try {
            preparedBilling = prepareAudioBilling(request, true);
        } catch (RuntimeException rejected) {
            throw notEntered(
                    request == null ? null : request.getBillingBudgetContext(),
                    "MEDIA_AUDIO_PRETASK_REJECTED",
                    rejected);
        }

        Long effectiveUserId = request.getUserId() != null ? request.getUserId() : getCurrentUserIdSafe();
        AiModelConfigVo modelConfig = preparedBilling.modelConfig();
        boolean deferredAudio = cn.tolim.righthand.application.core.media.provider.audio.OfficialAudioContractRegistry
                .hasExplicitOperation(modelConfig);
        String requestHash = buildRequestHash(MediaType.AUDIO.name(), request, effectiveUserId);
        request.setUserId(effectiveUserId);
        String requestJson = MediaTaskPayloadSanitizer.serializeRequest(request);
        BillingBudgetContext runtimeContext = request.getBillingBudgetContext();
        String logicalCallKey = runtimeContext != null && runtimeContext.isRunAuthorizationMode()
                ? runtimeContext.getLogicalCallKey()
                : request.getOfficialIdempotencyKey() != null
                        ? request.getOfficialIdempotencyKey()
                        : request.getCallId();
        RightHandMediaTask existing = StrUtil.isNotBlank(logicalCallKey)
                ? findTaskByIdempotencyKey(logicalCallKey)
                : findRecentTaskByHash(requestHash);
        if (existing != null) {
            assertOfficialAudioIdentity(existing, request, effectiveUserId, modelConfig.getModelCode());
            if (request.getOfficialIdempotencyKey() == null)
                validateMediaIdempotencyWinner(
                        existing,
                        request.getCallId(),
                        requestHash,
                        effectiveUserId,
                        request.getBizTaskId(),
                        request.getBizTaskType(),
                        MediaType.AUDIO,
                        modelConfig.getModelCode());
            assertExistingTaskIntent(existing, request.getBillingBudgetContext());
            if (request.getOfficialIdempotencyKey() == null)
                validateMediaIdempotencyWinner(
                        existing,
                        request.getCallId(),
                        requestHash,
                        effectiveUserId,
                        request.getBizTaskId(),
                        request.getBizTaskType(),
                        MediaType.AUDIO,
                        modelConfig.getModelCode());
            repairExistingIfOssMissing(existing);
            return toResponse(existing);
        }

        Long intendedTaskId = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        String executionPermit = operatorAdminId == null && !deferredAudio
                ? concurrencyLimiter.reserve(
                        intendedTaskId,
                        effectiveUserId,
                        modelConfig.getModelCode(),
                        modelConfig.getOfficialRelayProviderId())
                : null;
        boolean canRun = executionPermit != null;

        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(intendedTaskId);
        task.setExecutionPermitToken(executionPermit);
        task.setUserId(effectiveUserId);
        task.setProjectId(request.getProjectId());
        task.setEpisodeId(request.getEpisodeId());
        task.setMediaType(MediaType.AUDIO.name());
        cn.tolim.righthand.application.core.media.provider.AudioProviderClient client;
        try {
            client = resolveAudioClient(request.getModelName(), modelConfig);
        } catch (RuntimeException rejected) {
            concurrencyLimiter.abortReservation(executionPermit);
            throw notEntered(request.getBillingBudgetContext(), "MEDIA_AUDIO_ROUTE_REJECTED", rejected);
        }
        task.setProtocol(client.protocol());
        task.setModelName(modelConfig.getModelCode());
        captureProviderRoute(task, modelConfig);
        task.setPrompt(limitTaskPromptSummary(request.getTtsText()));
        task.setRequestHash(requestHash);
        task.setIdempotencyKey(StrUtil.blankToDefault(logicalCallKey, null));
        task.setRequestJson(requestJson);
        task.setStatus(canRun ? MediaTaskStatus.PENDING.name() : MediaTaskStatus.QUEUED.name());
        task.setBillingStatus(MediaBillingStatus.INIT.name());
        task.setRetryCount(0);
        task.setBizTaskId(request.getBizTaskId());
        task.setBizTaskType(request.getBizTaskType());
        task.setParentTaskId(request.getParentTaskId());
        task.setCallbackRecordId(request.getRecordId());
        task.setCallbackCategory(request.getCategory());
        fillCreateInfo(task);
        try {
            requiresNewTxTemplate.executeWithoutResult(s -> {
                modelReferenceGuard.assertInvocationCurrent(modelConfig.getId(), modelConfig.getConfigVersion());
                rightHandMediaTaskMapper.insert(task);
                mediaTaskIntentAdmissionGate.claimNewBeforeCommit(task, request.getBillingBudgetContext());
                if (operatorAdminId == null)
                    billingFacadeService.prepareBilling(task, modelConfig, preparedBilling.billingInput());
                else
                    billingFacadeService.prepareOperatorBilling(
                            task, modelConfig, preparedBilling.billingInput(), operatorAdminId);
                updateTaskWithPayloadArchive(task);
            });
        } catch (DuplicateKeyException duplicate) {
            if (canRun) releaseConcurrencyAfterCompletion(task);
            RightHandMediaTask winner = findTaskByIdempotencyKey(logicalCallKey);
            if (winner == null) throw duplicate;
            assertOfficialAudioIdentity(winner, request, effectiveUserId, modelConfig.getModelCode());
            if (request.getOfficialIdempotencyKey() == null)
                validateMediaIdempotencyWinner(
                        winner,
                        request.getCallId(),
                        requestHash,
                        effectiveUserId,
                        request.getBizTaskId(),
                        request.getBizTaskType(),
                        MediaType.AUDIO,
                        modelConfig.getModelCode());
            assertExistingTaskIntent(winner, request.getBillingBudgetContext());
            repairExistingIfOssMissing(winner);
            return toResponse(winner);
        } catch (Exception freezeEx) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.3", task.getId()),
                    freezeEx);
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            refundFrozenIfNeeded(task, "音频预冻结失败退回");
            throw freezeEx;
        }
        if (!canRun) {
            if (deferredAudio || operatorAdminId != null) dispatchDeferredTask(task.getId());
            return toResponse(task);
        }
        doSubmitToProvider(task);
        return toResponse(task);
    }

    private void assertOfficialAudioIdentity(
            RightHandMediaTask task, MediaAudioGenerateRequest request, Long userId, String modelCode) {
        if (request.getOfficialIdempotencyKey() == null) return;
        String storedDigest = null;
        try {
            storedDigest = JSONUtil.parseObj(task.getRequestJson()).getStr("officialInputDigest");
        } catch (Exception ignored) {
        }
        if (!Objects.equals(userId, task.getUserId())
                || !Objects.equals(modelCode, task.getModelName())
                || request.getOfficialInputDigest() == null
                || !Objects.equals(request.getOfficialInputDigest(), storedDigest))
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.2"));
    }

    private void validateAudioParameters(
            cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest request) {
        if (Objects.nonNull(request.getEmotionScale())
                && (request.getEmotionScale() < 1 || request.getEmotionScale() > 5)) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.4",
                    request.getEmotionScale()));
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.14"));
        }
        if (Objects.nonNull(request.getSpeechRate())
                && (request.getSpeechRate() < -50 || request.getSpeechRate() > 100)) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.5",
                    request.getSpeechRate()));
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.15"));
        }
        if (Objects.nonNull(request.getLoudnessRate())
                && (request.getLoudnessRate() < -50 || request.getLoudnessRate() > 100)) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.6",
                    request.getLoudnessRate()));
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.16"));
        }
        if (Objects.nonNull(request.getPitch()) && (request.getPitch() < -12 || request.getPitch() > 12)) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.7", request.getPitch()));
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.17"));
        }
        if (StringUtils.isNotBlank(request.getAudioFormat())) {
            String format = request.getAudioFormat().trim().toLowerCase(Locale.ROOT);
            if (!AUDIO_FORMATS.contains(format)) {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.8",
                        request.getAudioFormat()));
                throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.18"));
            }
            request.setAudioFormat(format);
        }
        if (Objects.nonNull(request.getSampleRate()) && !AUDIO_SAMPLE_RATES.contains(request.getSampleRate())) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.9",
                    request.getSampleRate()));
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.19"));
        }
    }

    private cn.tolim.righthand.application.core.media.provider.AudioProviderClient resolveAudioClient(
            String requestModel, AiModelConfigVo modelConfig) {
        if (modelConfig != null
                && cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes.isHeart(
                        modelConfig.getInvocationMode())) {
            // HEART models are submitted through the Heart gateway, never through a legacy vendor client.
            return cn.tolim.righthand.application.core.media.provider.HeartMediaRuntimeClients.audio(
                    modelConfig.getProtocol());
        }
        if (modelConfig != null && StringUtils.isNotBlank(modelConfig.getCapabilityCode()))
            return getAudioClientByProtocol(modelConfig.getProtocol());
        String providerCode = modelConfig == null ? null : modelConfig.getProviderCode();
        if (providerCode != null && !providerCode.isBlank()) {
            List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> byCode =
                    audioProviderClients.stream()
                            .filter(it -> it.supportsProviderCode(providerCode))
                            .toList();
            if (byCode.size() == 1) {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.10", providerCode));
                return byCode.get(0);
            }
            if (byCode.size() > 1) {
                List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> byProtocol =
                        byCode.stream()
                                .filter(it -> it.supportsProtocol(modelConfig.getProtocol()))
                                .toList();
                if (byProtocol.size() == 1) return byProtocol.get(0);
                log.error(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.11",
                        providerCode,
                        modelConfig.getProtocol(),
                        byProtocol.size()));
                throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(
                        Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.8"));
            }
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.12", providerCode));
        }

        String capabilityProvider = parseCapabilityJsonProvider(modelConfig);
        if (capabilityProvider != null && !capabilityProvider.isBlank()) {
            List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> byCapability =
                    audioProviderClients.stream()
                            .filter(it -> it.supportsProviderCode(capabilityProvider))
                            .toList();
            if (byCapability.size() == 1) {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.13",
                        capabilityProvider));
                return byCapability.get(0);
            }
            if (byCapability.size() > 1) {
                List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> byProtocol =
                        byCapability.stream()
                                .filter(it -> it.supportsProtocol(modelConfig.getProtocol()))
                                .toList();
                if (byProtocol.size() == 1) return byProtocol.get(0);
                log.error(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.14",
                        capabilityProvider,
                        modelConfig.getProtocol(),
                        byProtocol.size()));
                throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(
                        Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.8"));
            }
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.15", capabilityProvider));
        }

        String effectiveModel =
                cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                        modelConfig, requestModel);
        if (StringUtils.isNotBlank(effectiveModel)) {
            List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> byModel =
                    audioProviderClients.stream()
                            .filter(it -> it.supportsModel(effectiveModel))
                            .toList();
            if (byModel.size() == 1) {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.16", effectiveModel));
                return byModel.get(0);
            }
        }

        List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> byProtocol =
                audioProviderClients.stream()
                        .filter(it -> it.supportsProtocol(
                                cn.tolim.righthand.application.core.media.constants.VolcengineTtsConstants
                                        .PROTOCOL_TTS))
                        .toList();
        if (byProtocol.size() == 1) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.17",
                    cn.tolim.righthand.application.core.media.constants.VolcengineTtsConstants.PROTOCOL_TTS));
            return byProtocol.get(0);
        }
        throw MediaPreparationErrorCode.MODEL_UNAVAILABLE.reject(
                Messages.get("error.application_core.media.service.impl.media_generation_service_impl.61"));
    }

    private String parseCapabilityJsonProvider(AiModelConfigVo modelConfig) {
        if (modelConfig == null
                || modelConfig.getCapabilityJson() == null
                || modelConfig.getCapabilityJson().isBlank()) {
            return null;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode root =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(modelConfig.getCapabilityJson());
            com.fasterxml.jackson.databind.JsonNode node = root.get("provider");
            if (node != null && !node.isNull() && !node.asText().isBlank()) {
                return node.asText().trim();
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.18",
                    modelConfig.getModelCode(),
                    e.getMessage()));
        }
        return null;
    }

    @Override
    public MediaTaskResponse generateText(MediaTextGenerateRequest request) {
        return createTextTask(request, false, null);
    }

    @Override
    public MediaTaskResponse submitText(MediaTextGenerateRequest request) {
        return submitText(request, null);
    }

    @Override
    public MediaTaskResponse submitText(MediaTextGenerateRequest request, java.util.function.LongConsumer onPrepared) {
        return createTextTask(request, true, onPrepared);
    }

    private MediaTaskResponse createTextTask(
            MediaTextGenerateRequest request, boolean deferred, java.util.function.LongConsumer onPrepared) {
        Long effectiveUserId = request.getUserId() != null ? request.getUserId() : getCurrentUserIdSafe();
        PreparedMediaBillingInput preparedBilling;
        try {
            preparedBilling = prepareTextBilling(request, true);
        } catch (RuntimeException rejected) {
            throw notEntered(
                    request == null ? null : request.getBillingBudgetContext(),
                    "MEDIA_TEXT_PRETASK_REJECTED",
                    rejected);
        }
        AiModelConfigVo modelConfig = preparedBilling.modelConfig();
        String requestJson = MediaTaskPayloadSanitizer.serializeRequest(request);
        String requestHash = buildRequestHash(MediaType.TEXT.name(), request, effectiveUserId);
        RightHandMediaTask existing = StrUtil.isNotBlank(request.getCallId())
                ? findTaskByIdempotencyKey(request.getCallId())
                : findRecentTaskByHash(requestHash);
        if (existing != null) {
            if (StrUtil.isNotBlank(request.getCallId())) {
                validateTextIdempotencyWinner(existing, request, effectiveUserId, modelConfig.getModelCode());
            }
            assertExistingTaskIntent(existing, request.getBillingBudgetContext());
            if (onPrepared != null) onPrepared.accept(existing.getId());
            return toResponse(existing);
        }
        TextProviderClient client;
        try {
            client = resolveTextClient(request.getModelName(), modelConfig);
            client.validateProviderConfiguration(modelConfig, request);
        } catch (RuntimeException rejected) {
            throw notEntered(request.getBillingBudgetContext(), "MEDIA_TEXT_ROUTE_REJECTED", rejected);
        }
        Long intendedTaskId = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        String executionPermit = !deferred
                ? concurrencyLimiter.reserve(
                        intendedTaskId,
                        effectiveUserId,
                        modelConfig.getModelCode(),
                        modelConfig.getOfficialRelayProviderId())
                : null;
        boolean canRun = executionPermit != null;
        if (!canRun
                && cn.tolim.righthand.application.core.tokendance.provider.text.TokenDanceToolMessages.isToolTurn(
                        modelConfig, request)) {
            if (request.getBillingBudgetContext() != null
                    && request.getBillingBudgetContext().isRunAuthorizationMode()) {
                throw new MediaSubmissionNotEnteredException(
                        "MEDIA_TEXT_QUEUE_REJECTED",
                        new ServiceException("MEDIA_TEXT_QUEUE_REJECTED"),
                        request.getBillingBudgetContext());
            }
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.10"));
        }
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(intendedTaskId);
        task.setExecutionPermitToken(executionPermit);
        task.setUserId(effectiveUserId);
        task.setProjectId(request.getProjectId());
        task.setEpisodeId(request.getEpisodeId());
        task.setMediaType(MediaType.TEXT.name());
        task.setProtocol(client.protocol());
        task.setModelName(modelConfig.getModelCode());
        captureProviderRoute(task, modelConfig);
        task.setPrompt(summarizeTextPromptForTask(request));
        task.setRequestHash(requestHash);
        task.setIdempotencyKey(StrUtil.blankToDefault(request.getCallId(), null));
        task.setRequestJson(requestJson);
        task.setStatus(canRun ? MediaTaskStatus.PENDING.name() : MediaTaskStatus.QUEUED.name());
        boolean exempt = request.getBillingExempt() != null && request.getBillingExempt();
        task.setBillingStatus(exempt ? null : MediaBillingStatus.INIT.name());
        task.setRetryCount(0);
        task.setBizTaskId(request.getBizTaskId());
        task.setBizTaskType(request.getBizTaskType());
        fillCreateInfo(task);
        try {
            requiresNewTxTemplate.executeWithoutResult(s -> {
                if (!exempt && StrUtil.isNotBlank(request.getBillingAttemptId())) {
                    extractBillingService.assertRollingTextCallExecution(
                            request.getBizTaskId(), effectiveUserId, request.getBillingAttemptId());
                }
                modelReferenceGuard.assertInvocationCurrent(modelConfig.getId(), modelConfig.getConfigVersion());
                rightHandMediaTaskMapper.insert(task);
                mediaTaskIntentAdmissionGate.claimNewBeforeCommit(task, request.getBillingBudgetContext());
                if (!exempt) {
                    if (request.getBillingBudgetContext() != null) {
                        billingFacadeService.prepareBilling(task, modelConfig, preparedBilling.billingInput());
                    } else {
                        billingFacadeService.prepareBilling(
                                task, modelConfig, preparedBilling.billingInput(), request.getAuthorizedPreHoldCap());
                    }
                }
                updateTaskWithPayloadArchive(task);
            });
        } catch (DuplicateKeyException duplicate) {
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            RightHandMediaTask winner = findTaskByIdempotencyKey(request.getCallId());
            if (winner != null) {
                validateTextIdempotencyWinner(winner, request, effectiveUserId, modelConfig.getModelCode());
                assertExistingTaskIntent(winner, request.getBillingBudgetContext());
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.19",
                        request.getCallId(),
                        winner.getId()));
                if (onPrepared != null) onPrepared.accept(winner.getId());
                return toResponse(winner);
            }
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
        } catch (Exception freezeEx) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.20", task.getId()),
                    freezeEx);
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            if (!exempt) {
                refundFrozenIfNeeded(task, "文本预冻结失败退回");
            }
            BillingBudgetContext budgetContext = request.getBillingBudgetContext();
            if (budgetContext != null && budgetContext.isRunAuthorizationMode()) {
                throw normalizedNotEntered(budgetContext, freezeEx);
            }
            throw freezeEx;
        }
        if (deferred) {
            if (onPrepared != null) {
                try {
                    onPrepared.accept(task.getId());
                } catch (RuntimeException bindingFailure) {
                    try {
                        cancelTextTask(task.getId(), effectiveUserId);
                    } catch (RuntimeException cancelFailure) {
                        bindingFailure.addSuppressed(cancelFailure);
                    }
                    throw bindingFailure;
                }
            }
            dispatchDeferredTask(task.getId());
            return toResponse(task);
        }
        if (!canRun) {
            return toResponse(task);
        }
        doSubmitToProvider(task, request);
        return toResponse(task);
    }

    private void assertExistingTaskIntent(RightHandMediaTask task, BillingBudgetContext context) {
        boolean managedTask = task != null && BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType());
        boolean managedContext = context != null && context.isRunAuthorizationMode();
        if (!managedTask && !managedContext) return;
        requiresNewTxTemplate.executeWithoutResult(
                status -> mediaTaskIntentAdmissionGate.assertExistingReplay(task, context));
    }

    private RuntimeException notEntered(BillingBudgetContext context, String evidenceCode, RuntimeException failure) {
        if (context != null && context.isRunAuthorizationMode()) {
            return new MediaSubmissionNotEnteredException(evidenceCode, failure, context);
        }
        return failure;
    }

    private MediaSubmissionNotEnteredException normalizedNotEntered(BillingBudgetContext context, Throwable failure) {
        TaskErrorResult normalized = ErrorNormalizer.normalize(failure);
        String errorCode = normalized == null || StrUtil.isBlank(normalized.getErrorCode())
                ? TaskErrorCode.UNKNOWN.name()
                : normalized.getErrorCode();
        try {
            TaskErrorCode.valueOf(errorCode);
        } catch (IllegalArgumentException unknownCode) {
            errorCode = TaskErrorCode.UNKNOWN.name();
        }
        return new MediaSubmissionNotEnteredException(errorCode, failure, context);
    }

    @Override
    public void generateTextStream(MediaTextGenerateRequest request, MediaTextStreamSink sink) {
        Long effectiveUserId;
        AiModelConfigVo modelConfig;
        TextProviderClient client;
        boolean toolTurn;
        try {
            restoreTextTurnContext(request);
            TextGenerationControl.normalize(request, true);
            validateTextRequest(request);
            effectiveUserId = request.getUserId() != null ? request.getUserId() : getCurrentUserIdSafe();
            modelConfig = invocationResolver.select(resolveTextModel(request), request.getCapabilityCode());
            invocationResolver.normalize(modelConfig, request);
            verifiedMediaInputService.text(modelConfig, request);
            verifiedMediaInputService.normalizeText(modelConfig, request, true);
            TextOutputLimitResolver.normalize(request, modelConfig);
            client = resolveTextClient(request.getModelName(), modelConfig);
            client.validateProviderConfiguration(modelConfig, request);
            client.validateRequest(modelConfig, request);
            toolTurn = cn.tolim.righthand.application.core.tokendance.provider.text.TokenDanceToolMessages.isToolTurn(
                    modelConfig, request);
        } catch (RuntimeException rejected) {
            throw notEntered(
                    request == null ? null : request.getBillingBudgetContext(),
                    "MEDIA_TEXT_STREAM_PRETASK_REJECTED",
                    rejected);
        }
        String requestJson = MediaTaskPayloadSanitizer.serializeRequest(request);
        String requestHash = buildRequestHash(MediaType.TEXT.name(), request, effectiveUserId);
        RightHandMediaTask existing =
                StrUtil.isNotBlank(request.getCallId()) ? findTaskByIdempotencyKey(request.getCallId()) : null;
        if (existing != null) {
            validateTextIdempotencyWinner(existing, request, effectiveUserId, modelConfig.getModelCode());
            assertExistingTaskIntent(existing, request.getBillingBudgetContext());
            notifyExistingTextStream(sink, existing);
            return;
        }
        if (toolTurn
                && !sink.supportsToolMessages()
                && request.getBillingBudgetContext() != null
                && request.getBillingBudgetContext().isRunAuthorizationMode()) {
            throw new MediaSubmissionNotEnteredException(
                    "MEDIA_TEXT_STREAM_TOOL_MESSAGES_UNSUPPORTED",
                    new ServiceException("MEDIA_TEXT_STREAM_TOOL_MESSAGES_UNSUPPORTED"),
                    request.getBillingBudgetContext());
        }
        if (toolTurn && !sink.supportsToolMessages())
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.11"));
        Long intendedTaskId = com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();
        String executionPermit = concurrencyLimiter.reserve(
                intendedTaskId, effectiveUserId, modelConfig.getModelCode(), modelConfig.getOfficialRelayProviderId());
        boolean canRun = executionPermit != null;
        if (!canRun
                && toolTurn
                && request.getBillingBudgetContext() != null
                && request.getBillingBudgetContext().isRunAuthorizationMode()) {
            throw new MediaSubmissionNotEnteredException(
                    "MEDIA_TEXT_STREAM_QUEUE_REJECTED",
                    new ServiceException("MEDIA_TEXT_STREAM_QUEUE_REJECTED"),
                    request.getBillingBudgetContext());
        }
        if (!canRun && toolTurn)
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.10"));
        boolean exempt = Boolean.TRUE.equals(request.getBillingExempt());

        RightHandMediaTask task =
                buildTextStreamTask(request, requestJson, modelConfig, client, canRun, effectiveUserId, requestHash);
        task.setId(intendedTaskId);
        task.setExecutionPermitToken(executionPermit);
        try {
            requiresNewTxTemplate.executeWithoutResult(status -> {
                if (!exempt && StrUtil.isNotBlank(request.getBillingAttemptId())) {
                    extractBillingService.assertRollingTextCallExecution(
                            request.getBizTaskId(), effectiveUserId, request.getBillingAttemptId());
                }
                modelReferenceGuard.assertInvocationCurrent(modelConfig.getId(), modelConfig.getConfigVersion());
                rightHandMediaTaskMapper.insert(task);
                mediaTaskIntentAdmissionGate.claimNewBeforeCommit(task, request.getBillingBudgetContext());
                if (!exempt) {
                    BillingInput billingInput = BillingInputExtractor.fromTextRequest(request, modelConfig);
                    billingFacadeService.prepareBilling(task, modelConfig, billingInput);
                }
                updateTaskWithPayloadArchive(task);
            });
        } catch (DuplicateKeyException duplicate) {
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            RightHandMediaTask winner = findTaskByIdempotencyKey(request.getCallId());
            if (winner != null) {
                validateTextIdempotencyWinner(winner, request, effectiveUserId, modelConfig.getModelCode());
                assertExistingTaskIntent(winner, request.getBillingBudgetContext());
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.21",
                        request.getCallId(),
                        winner.getId()));
                notifyExistingTextStream(sink, winner);
                return;
            }
            safeNotifyTextSink(
                    task.getId(),
                    "failed",
                    () -> sink.onFailed(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8")));
            return;
        } catch (MediaSubmissionNotEnteredException notEntered) {
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            throw notEntered;
        } catch (RuntimeException prepareError) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.22",
                            task.getId(),
                            prepareError.getClass().getSimpleName()),
                    prepareError);
            if (!exempt) {
                refundFrozenIfNeeded(task, "流式文本准备失败退回");
            }
            if (canRun) {
                releaseConcurrencyAfterCompletion(task);
            }
            BillingBudgetContext budgetContext = request.getBillingBudgetContext();
            if (budgetContext != null && budgetContext.isRunAuthorizationMode()) {
                throw normalizedNotEntered(budgetContext, prepareError);
            }
            String userMessage =
                    TaskErrorPresentation.fromThrowable(prepareError, "系统繁忙").getMessage();
            safeNotifyTextSink(task.getId(), "failed", () -> sink.onFailed(userMessage));
            return;
        }

        try {
            sink.onTaskPrepared(task.getId());
        } catch (RuntimeException attachError) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.23",
                            task.getId(),
                            attachError.getClass().getSimpleName()),
                    attachError);
            boolean terminalWon = finishTextStreamFailure(task, "业务关联失败", null, task.getStatus(), null);
            if (terminalWon) {
                afterTextStreamTerminalCommitted(task, canRun);
                safeNotifyTextSink(
                        task.getId(),
                        "failed",
                        () -> sink.onFailed(Messages.get(
                                "error.application_core.billing.service.impl.account_update_service_impl.1")));
            } else {
                notifyTextFailureOrDetach(task, sink);
            }
            return;
        }

        if (!canRun) {
            notifyTextFailureOrDetach(task, sink);
            return;
        }

        try {
            TextStreamCancellationControl control = new TextStreamCancellationControl();
            activeTextStreams.put(task.getId(), control);
            boolean accepted = executeTextStreamAsync(
                    control, () -> runTextStreamWorker(request, modelConfig, client, sink, task, control));
            if (!accepted) {
                activeTextStreams.remove(task.getId(), control);
                rejectPreparedTextStreamTask(task, sink, null);
            }
        } catch (Exception rejectEx) {
            activeTextStreams.remove(task.getId());
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.24",
                            task.getId(),
                            rejectEx.getClass().getSimpleName()),
                    rejectEx);
            rejectPreparedTextStreamTask(task, sink, rejectEx);
        }
    }

    private boolean executeTextStreamAsync(TextStreamCancellationControl control, Runnable worker) {
        if (threadPoolTaskExecutor.getThreadPoolExecutor().isShutdown()) {
            return false;
        }
        Thread submitThread = Thread.currentThread();
        AtomicBoolean callerRunsFallback = new AtomicBoolean(false);
        AtomicBoolean executeReturned = new AtomicBoolean(false);
        FutureTask<Void> future = new FutureTask<>(() -> {
            if (Thread.currentThread() == submitThread && !executeReturned.get()) {
                callerRunsFallback.set(true);
                return null;
            }
            worker.run();
            return null;
        });
        control.attach(future);
        threadPoolTaskExecutor.execute(future);
        executeReturned.set(true);
        return !callerRunsFallback.get();
    }

    private void rejectPreparedTextStreamTask(
            RightHandMediaTask task, MediaTextStreamSink sink, Throwable rejectError) {
        if (rejectError == null) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.25", task.getId()));
        }
        boolean terminalWon = finishTextStreamFailure(task, "系统繁忙", null, MediaTaskStatus.PENDING.name(), null);
        if (terminalWon) {
            afterTextStreamTerminalCommitted(task, true);
            safeNotifyTextSink(
                    task.getId(),
                    "rejected",
                    () -> sink.onFailed(
                            Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1")));
        }
    }

    private RightHandMediaTask buildTextStreamTask(
            MediaTextGenerateRequest request,
            String requestJson,
            AiModelConfigVo modelConfig,
            TextProviderClient client,
            boolean canRun,
            Long effectiveUserId,
            String requestHash) {
        RightHandMediaTask task = new RightHandMediaTask();
        task.setUserId(effectiveUserId);
        task.setProjectId(request.getProjectId());
        task.setEpisodeId(request.getEpisodeId());
        task.setMediaType(MediaType.TEXT.name());
        task.setProtocol(client.protocol());
        task.setModelName(modelConfig.getModelCode());
        captureProviderRoute(task, modelConfig);
        task.setPrompt(summarizeTextPromptForTask(request));
        task.setRequestHash(requestHash);
        task.setIdempotencyKey(StrUtil.blankToDefault(request.getCallId(), null));
        task.setRequestJson(requestJson);
        task.setStatus(canRun ? MediaTaskStatus.PENDING.name() : MediaTaskStatus.QUEUED.name());
        task.setBillingStatus(Boolean.TRUE.equals(request.getBillingExempt()) ? null : MediaBillingStatus.INIT.name());
        task.setRetryCount(0);
        task.setBizTaskId(request.getBizTaskId());
        task.setBizTaskType(request.getBizTaskType());
        fillCreateInfo(task);
        return task;
    }

    private void notifyExistingTextStream(MediaTextStreamSink sink, RightHandMediaTask existing) {
        try {
            sink.onTaskPrepared(existing.getId());
        } catch (RuntimeException attachError) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.26",
                    existing.getId(),
                    attachError.getClass().getSimpleName()));
            safeNotifyTextSink(
                    existing.getId(),
                    "failed",
                    () -> sink.onFailed(Messages.get(
                            "error.application_core.media.service.impl.media_generation_service_impl.62")));
            return;
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(existing.getStatus())) {
            if (cn.tolim.righthand.application.core.media.provider.TextToolResultSupport.read(existing) != null) {
                safeNotifyTextSink(
                        existing.getId(),
                        "tool_context_unavailable",
                        () -> sink.onFailed(Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.63")));
                return;
            }
            safeNotifyTextSink(
                    existing.getId(),
                    "done",
                    () -> sink.onDone(StrUtil.blankToDefault(existing.getResultText(), ""), null));
            return;
        }
        if (MediaTaskStatus.FAILED.name().equals(existing.getStatus())) {
            safeNotifyTextSink(
                    existing.getId(),
                    "failed",
                    () -> sink.onFailed(
                            StrUtil.blankToDefault(
                                    existing.getErrorMessage(),
                                    Messages.get(
                                            "error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"))));
            return;
        }
        if (MediaTaskStatus.CANCELLED.name().equals(existing.getStatus())) {
            safeNotifyTextSink(
                    existing.getId(),
                    "failed",
                    () -> sink.onFailed(Messages.get(
                            "error.application_core.media.service.impl.media_generation_service_impl.64")));
            return;
        }
        safeNotifyTextSink(existing.getId(), "detached", () -> sink.onDetached(existing.getId()));
    }

    private void runTextStreamWorker(
            MediaTextGenerateRequest request,
            AiModelConfigVo modelConfig,
            TextProviderClient client,
            MediaTextStreamSink sink,
            RightHandMediaTask task,
            TextStreamCancellationControl control) {
        StringBuilder aggregated = new StringBuilder();
        StringBuilder raw = new StringBuilder();
        var protocolDiagnostics = sink.supportsToolMessages()
                ? new cn.tolim.righthand.application.core.media.provider.TextStreamProtocolDiagnostics()
                : null;
        AtomicBoolean streamFailed = new AtomicBoolean(false);
        AtomicReference<String> errRef = new AtomicReference<>();
        AtomicReference<Map<String, Object>> capturedUsage = new AtomicReference<>();
        AtomicReference<MediaTextGenerateRequest.TextMessageItem> toolMessage = new AtomicReference<>();
        boolean textProviderStartMarked = false;
        boolean providerCallEntered = false;
        MediaProviderRouteHealth.Attempt routeAttempt = MediaProviderRouteHealth.Attempt.NONE;
        try (var requestLog = cn.tolim.righthand.application.core.model.requestlog.ModelRequestLogCapture.task(task);
                var executionTransport =
                        cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope.open()) {
            concurrencyLimiter.activate(task, executionTransport::cancel);
            restoreTextTurnContext(request);
            modelOutboundResourcePreparer.prepare(modelConfig, request);
            client.validateProviderConfiguration(modelConfig, request);
            client.validateRequest(modelConfig, request);
            routeAttempt = providerRouteHealth.admit(modelConfig);
            markTextProviderCallStarted(task, request);
            textProviderStartMarked = true;
            mediaSubmissionAdmissionGate.admitBeforeProvider(task);
            concurrencyLimiter.requireOwned(task);
            providerCallEntered = true;
            publishAssistantTextStreamSafely(task, request, "STARTED", null);
            var replyPreview = new cn.tolim.righthand.application.core.runtime.assistant.NativeAssistantReplyPreview(
                    request.getAssistantNativeToolBindingsJson());
            client.streamChat(modelConfig, request, new TextStreamCallbacks() {
                @Override
                public void onProtocolFrame(com.fasterxml.jackson.databind.JsonNode frame) {
                    if (protocolDiagnostics != null) protocolDiagnostics.accept(frame);
                }

                @Override
                public void onProtocolEndMarker() {
                    if (protocolDiagnostics != null) protocolDiagnostics.endMarker();
                }

                @Override
                public void onResponseBody(AutoCloseable responseBody) {
                    control.attachResponseBody(responseBody);
                }

                @Override
                public void onDelta(String textDelta) {
                    if (isTextStreamCancellationRequested(task.getId(), control)) {
                        throw new CancellationException(Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.12"));
                    }
                    if (textDelta != null) {
                        aggregated.append(textDelta);
                        if (!control.updatePartialIfActive(aggregated.toString())) {
                            throw new CancellationException(Messages.get(
                                    "error.application_core.media.service.impl.media_generation_service_impl.12"));
                        }
                        safeNotifyTextSink(task.getId(), "delta", () -> sink.onDelta(textDelta));
                        publishAssistantTextStreamSafely(task, request, "TEXT", textDelta);
                    }
                }

                @Override
                public void onProviderReasoningDelta(String content) {
                    if (content != null && Boolean.TRUE.equals(request.getIncludeReasoning())) {
                        publishAssistantTextStreamSafely(task, request, "PROVIDER_REASONING", content);
                        safeNotifyTextSink(
                                task.getId(), "provider_reasoning_delta", () -> sink.onProviderReasoningDelta(content));
                    }
                }

                @Override
                public void onPublicReasoningSummaryDelta(String reasoningDelta) {
                    if (reasoningDelta != null && Boolean.TRUE.equals(request.getIncludeReasoning())) {
                        publishAssistantTextStreamSafely(task, request, "REASONING", reasoningDelta);
                        safeNotifyTextSink(
                                task.getId(),
                                "reasoning_delta",
                                () -> sink.onPublicReasoningSummaryDelta(reasoningDelta));
                    }
                }

                @Override
                public void onToolMessage(MediaTextGenerateRequest.TextMessageItem message) {
                    if (!sink.supportsToolMessages())
                        throw new ServiceException(Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.11"));
                    if (protocolDiagnostics != null) protocolDiagnostics.verifyToolMessage(message);
                    toolMessage.set(message);
                }

                @Override
                public String projectPublicTextPreview(String eventJson) {
                    return replyPreview.accept(eventJson);
                }

                @Override
                public void onPublicTextPreviewDelta(String visible) {
                    if (visible != null && !visible.isEmpty())
                        publishAssistantTextStreamSafely(task, request, "TEXT", visible);
                }

                @Override
                public void onSseDataLine(String dataLine) {
                    if (raw.length() < TEXT_STREAM_RAW_MAX_CHARS && dataLine != null) {
                        int room = TEXT_STREAM_RAW_MAX_CHARS - raw.length();
                        if (room <= 0) {
                            return;
                        }
                        String part = dataLine.length() <= room ? dataLine : dataLine.substring(0, room);
                        raw.append(part).append('\n');
                    }
                }

                @Override
                public void onError(String message, Throwable cause) {
                    streamFailed.set(true);
                    if (cause instanceof ServiceException serviceException
                            && TaskErrorSnapshot.read(serviceException.getTaskErrorJson()) != null) {
                        task.setErrorDetailJson(serviceException.getTaskErrorJson());
                    }
                    String safeMessage = ProviderErrorSanitizer.safeMessage(
                            message,
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.65"));
                    errRef.set(safeMessage);
                    log.error(Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.27",
                            task.getId(),
                            cause == null ? "upstream" : cause.getClass().getSimpleName()));
                }

                @Override
                public void onComplete() {}

                @Override
                public void onUsage(Map<String, Object> usage) {
                    capturedUsage.updateAndGet(current -> ProviderUsageSupport.merge(current, usage));
                    Object inputTokens = usage == null ? null : usage.get("input_tokens");
                    Object outputTokens = usage == null ? null : usage.get("output_tokens");
                    Object totalTokens = usage == null ? null : usage.get("total_tokens");
                    Object promptTokens = usage == null ? null : usage.get("prompt_tokens");
                    Object completionTokens = usage == null ? null : usage.get("completion_tokens");
                    Object effectiveTotal = totalTokens != null
                            ? totalTokens
                            : sumTokensSafely(
                                    promptTokens != null ? promptTokens : inputTokens,
                                    completionTokens != null ? completionTokens : outputTokens);
                    log.info(Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.28",
                            task.getId(),
                            task.getBizTaskId(),
                            task.getBizTaskType(),
                            modelConfig == null ? null : modelConfig.getModelCode(),
                            task.getModelName(),
                            promptTokens != null ? promptTokens : inputTokens,
                            completionTokens != null ? completionTokens : outputTokens,
                            inputTokens,
                            outputTokens,
                            effectiveTotal));
                }
            });

            String rawSnapshot = raw.length() >= TEXT_STREAM_RAW_MAX_CHARS ? raw + "\n...[truncated]" : raw.toString();

            if (streamFailed.get()) {
                providerRouteHealth.streamFinished(routeAttempt, false, task.getErrorDetailJson());
                routeAttempt = MediaProviderRouteHealth.Attempt.NONE;
                if (StringUtils.isBlank(aggregated)
                        && StringUtils.isNotBlank(errRef.get())
                        && isEmptyContentError(errRef.get())) {
                    markEmptyTextResult(task);
                }
                boolean terminalWon = finishTextStreamFailureSafely(
                        task, errRef.get(), null, MediaTaskStatus.PENDING.name(), capturedUsage.get(), sink);
                if (terminalWon) {
                    afterTextStreamTerminalCommitted(task, true);
                    safeNotifyTextSink(
                            task.getId(),
                            "failed",
                            () -> sink.onFailed(
                                    StringUtils.defaultIfBlank(
                                            errRef.get(),
                                            Messages.get(
                                                    "error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"))));
                }
                return;
            }

            String aggregatedText = aggregated.toString();
            TaskErrorResult textValidation =
                    toolMessage.get() == null ? TaskSuccessValidator.validateText(aggregatedText) : null;
            if (textValidation != null) {
                log.error(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.29", task.getId()));
                task.setErrorDetailJson(TaskErrorSnapshot.write(textValidation));
                String failureMessage = textValidation.getUserMessage();
                boolean terminalWon = finishTextStreamFailureSafely(
                        task, failureMessage, null, MediaTaskStatus.PENDING.name(), capturedUsage.get(), sink);
                if (terminalWon) {
                    afterTextStreamTerminalCommitted(task, true);
                    safeNotifyTextSink(task.getId(), "failed", () -> sink.onFailed(textValidation.getUserMessage()));
                }
                return;
            }
            if (capturedUsage.get() == null) {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.30",
                        task.getId(),
                        task.getBizTaskId(),
                        task.getBizTaskType(),
                        modelConfig == null ? null : modelConfig.getModelCode(),
                        task.getModelName()));
            }
            if (toolMessage.get() != null) {
                toolMessage.get().setContent(aggregatedText);
                cn.tolim.righthand.application.core.media.provider.TextToolResultSupport.capture(
                        task, toolMessage.get());
                publishCapturedTextTurn(task);
            }
            providerRouteHealth.streamFinished(routeAttempt, true, null);
            routeAttempt = MediaProviderRouteHealth.Attempt.NONE;
            recordTextStreamProviderReceiptSafely(task, aggregatedText, toolMessage.get(), capturedUsage.get());
            boolean terminalWon = finishTextStreamSuccessSafely(task, aggregatedText, capturedUsage.get(), sink);
            if (terminalWon) {
                afterTextStreamTerminalCommitted(task, true);
                if (toolMessage.get() != null)
                    safeNotifyTextSink(task.getId(), "tool_message", () -> sink.onToolMessage(toolMessage.get()));
                safeNotifyTextSink(task.getId(), "done", () -> sink.onDone(aggregatedText, rawSnapshot));
            }

        } catch (CancellationException ex) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.31", task.getId()));
        } catch (MediaSubmissionDeferredException deferred) {
            boolean markerCleared = textProviderStartMarked && clearDeferredTextStartMarker(task);
            if (!markerCleared) {
                finishInterruptedSubmission(task, deferred);
            } else {
                boolean requeued = taskCompletionService.deferUnsubmittedTask(task.getId());
                log.info(
                        "budget-managed text stream submission deferred, taskId={}, requeued={}",
                        task.getId(),
                        requeued);
                if (!requeued) {
                    RightHandMediaTask current = rightHandMediaTaskMapper.selectById(task.getId());
                    if (current != null) {
                        task.setStatus(current.getStatus());
                        task.setBillingStatus(current.getBillingStatus());
                    }
                }
            }
            notifyTextFailureOrDetach(task, sink);
        } catch (ProviderSubmissionOutcomeUnknownException unknown) {
            finishInterruptedSubmission(task, unknown);
            notifyTextFailureOrDetach(task, sink);
        } catch (IOException ex) {
            if (providerCallEntered) providerRouteHealth.failed(routeAttempt, ex, task.getErrorDetailJson());
            if (finishTextStreamFailureAfterProviderEntry(task, providerCallEntered, sink, ex)) {
                return;
            }
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.32",
                    task.getId(),
                    ex.getClass().getSimpleName()));
            task.setErrorDetailJson(TaskErrorSnapshot.write(
                    ErrorNormalizer.normalize(String.valueOf(task.getId()), null, task.getModelName(), ex)));
            boolean terminalWon = finishTextStreamFailureSafely(
                    task,
                    ProviderErrorSanitizer.safeMessage(
                            ex.getMessage(), Messages.get("error.application_core.newapi.new_api_client.6")),
                    null,
                    MediaTaskStatus.PENDING.name(),
                    capturedUsage.get(),
                    sink);
            if (terminalWon) {
                afterTextStreamTerminalCommitted(task, true);
                safeNotifyTextSink(
                        task.getId(),
                        "failed",
                        () -> sink.onFailed(TaskErrorSnapshot.fromTask(task).getUserMessage()));
            }
        } catch (Exception ex) {
            if (finishTextStreamFailureAfterProviderEntry(task, providerCallEntered, sink, ex)) {
                providerRouteHealth.failed(routeAttempt, ex, task.getErrorDetailJson());
                return;
            }
            if (providerCallEntered) providerRouteHealth.failed(routeAttempt, ex, task.getErrorDetailJson());
            if (textProviderStartMarked && !providerCallEntered && !clearDeferredTextStartMarker(task)) {
                log.error(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.33",
                        task.getId(),
                        ex.getClass().getSimpleName()));
                finishInterruptedSubmission(task, ex);
                notifyTextFailureOrDetach(task, sink);
                return;
            }
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.34",
                    task.getId(),
                    ex.getClass().getSimpleName()));
            String evidenceSnapshot = ex
                            instanceof
                            cn.tolim.righthand.application.core.media.provider.TextResponseValidationException invalid
                    ? invalid.getTaskErrorJson()
                    : TextFailureBillingPolicy.snapshotFrom(ex);
            if (evidenceSnapshot != null) {
                task.setErrorDetailJson(evidenceSnapshot);
            } else if (TaskErrorSnapshot.read(task.getErrorDetailJson()) == null) {
                task.setErrorDetailJson(TaskErrorSnapshot.write(
                        ErrorNormalizer.normalize(String.valueOf(task.getId()), null, task.getModelName(), ex)));
            }
            boolean terminalWon = finishTextStreamFailureSafely(
                    task,
                    ProviderErrorSanitizer.safeMessage(
                            ex.getMessage(),
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.66")),
                    null,
                    MediaTaskStatus.PENDING.name(),
                    capturedUsage.get(),
                    sink);
            if (terminalWon) {
                afterTextStreamTerminalCommitted(task, true);
                safeNotifyTextSink(
                        task.getId(),
                        "failed",
                        () -> sink.onFailed(TaskErrorSnapshot.fromTask(task).getUserMessage()));
            }
        } finally {
            providerRouteHealth.abandoned(routeAttempt);
            if (protocolDiagnostics != null) {
                org.slf4j.LoggerFactory.getLogger("media-text-protocol")
                        .info(Messages.get(
                                "log.application_core.media.service.impl.media_generation_service_impl.35",
                                task.getId(),
                                protocolDiagnostics.snapshot()));
            }
            activeTextStreams.remove(task.getId(), control);
            closeTextExecutionSafely(task);
        }
    }

    @Override
    public MediaTaskResponse cancelTextTask(Long taskId, Long userId) {
        if (taskId == null || taskId <= 0 || userId == null || userId <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.13"));
        }
        RightHandMediaTask task = rightHandMediaTaskMapper.selectOne(new LambdaQueryWrapper<RightHandMediaTask>()
                .eq(RightHandMediaTask::getId, taskId)
                .eq(RightHandMediaTask::getUserId, userId)
                .eq(RightHandMediaTask::getMediaType, MediaType.TEXT.name()));
        if (task == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (MediaTaskStatus.CANCELLED.name().equals(task.getStatus())) {
            publishTextCancelSignalSafely(taskId);
            cancelLocalTextStreamSafely(taskId);
            return toResponse(rightHandMediaTaskMapper.selectById(taskId));
        }
        if (cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.NAME.equals(task.getProtocol())
                && StrUtil.isNotBlank(task.getProviderTaskId())
                && Set.of(
                                MediaTaskStatus.WAIT_POLL.name(),
                                MediaTaskStatus.WAIT_CALLBACK.name(),
                                MediaTaskStatus.PROCESSING.name(),
                                MediaTaskStatus.PENDING.name())
                        .contains(task.getStatus())) {
            ProviderTaskResult result =
                    getTextClient(task.getProtocol()).cancel(resolveTaskModelConfig(task), task.getProviderTaskId());
            if (Boolean.TRUE.equals(result.getQuerySuccessful()) && "cancelling".equals(result.getProviderStatus())) {
                return toResponse(task);
            }
            if (!Boolean.TRUE.equals(result.getQuerySuccessful())
                    || !Boolean.TRUE.equals(result.getTerminalConfirmed())) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.14"));
            }
            taskCompletionService.completeTask(taskId, result);
            return toResponse(rightHandMediaTaskMapper.selectById(taskId));
        }
        if (!MediaTaskStatus.PENDING.name().equals(task.getStatus())
                && !MediaTaskStatus.QUEUED.name().equals(task.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.15"));
        }
        if (cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.NAME.equals(task.getProtocol())
                && task.getUpstreamAcceptTime() != null) {
            var payload = com.alibaba.fastjson2.JSON.parseObject(task.getRequestJson());
            var options = payload == null ? null : payload.getJSONObject("options");
            if (cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.backgroundRequested(options)
                    || cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol.batchRequested(
                            options)) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.16"));
            }
        }

        String expectedStatus = task.getStatus();
        TextStreamCancellationControl control = activeTextStreams.get(taskId);
        String partialText = control == null ? task.getResultText() : control.partialText();
        task.setStatus(MediaTaskStatus.CANCELLED.name());
        task.setResultText(StrUtil.isBlank(partialText) ? null : partialText);
        task.setResponseJson(null);
        task.setErrorMessage(
                Messages.get("error.application_core.media.service.impl.media_generation_service_impl.12"));
        boolean terminalWon = finishTextStreamTerminal(task, expectedStatus, false, null);
        if (!terminalWon) {
            RightHandMediaTask current = rightHandMediaTaskMapper.selectById(taskId);
            if (current == null) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
            }
            if (!MediaTaskStatus.CANCELLED.name().equals(current.getStatus())) {
                if (MediaTaskStatus.PENDING.name().equals(current.getStatus())
                        || MediaTaskStatus.QUEUED.name().equals(current.getStatus())) {
                    return cancelTextTask(taskId, userId);
                }
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.15"));
            }
            return toResponse(current);
        }

        publishTextCancelSignalSafely(taskId);
        cancelLocalTextStreamSafely(taskId);
        afterTextStreamTerminalCommitted(task, MediaTaskStatus.PENDING.name().equals(expectedStatus));
        RightHandMediaTask current = rightHandMediaTaskMapper.selectById(taskId);
        return toResponse(current == null ? task : current);
    }

    private boolean isTextStreamCancellationRequested(Long taskId, TextStreamCancellationControl control) {
        if (control.isCancelled()) {
            return true;
        }
        if (!control.shouldCheckPersistentCancellation(TEXT_CANCEL_PERSISTENCE_CHECK_NANOS)) {
            return false;
        }
        RightHandMediaTask current = rightHandMediaTaskMapper.selectOne(new LambdaQueryWrapper<RightHandMediaTask>()
                .select(RightHandMediaTask::getStatus)
                .eq(RightHandMediaTask::getId, taskId));
        if (current != null && MediaTaskStatus.CANCELLED.name().equals(current.getStatus())) {
            control.cancel();
            return true;
        }
        return false;
    }

    private void publishTextCancelSignalSafely(Long taskId) {
        try {
            RedisUtils.publish(TEXT_CANCEL_CHANNEL, taskId);
        } catch (RuntimeException publishError) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.36",
                    taskId,
                    publishError.getClass().getSimpleName()));
        }
    }

    private void cancelLocalTextStream(Long taskId) {
        TextStreamCancellationControl control = activeTextStreams.get(taskId);
        if (control == null) {
            return;
        }
        String partialText = control.cancelAndGetPartial();
        if (StrUtil.isNotBlank(partialText)) {
            rightHandMediaTaskMapper.update(
                    null,
                    new LambdaUpdateWrapper<RightHandMediaTask>()
                            .eq(RightHandMediaTask::getId, taskId)
                            .eq(RightHandMediaTask::getStatus, MediaTaskStatus.CANCELLED.name())
                            .set(RightHandMediaTask::getResultText, partialText)
                            .set(RightHandMediaTask::getUpdateBy, "system")
                            .set(RightHandMediaTask::getUpdateTime, new Date()));
        }
    }

    private void cancelLocalTextStreamSafely(Long taskId) {
        try {
            cancelLocalTextStream(taskId);
        } catch (RuntimeException localCancelError) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.37",
                    taskId,
                    localCancelError.getClass().getSimpleName()));
        }
    }

    private boolean finishTextStreamSuccess(RightHandMediaTask task, String resultText, Map<String, Object> usage) {
        task.setStatus(MediaTaskStatus.SUCCEEDED.name());
        task.setResultText(resultText);
        if (task.getLiveTextTurn() == null) task.setResponseJson(null);
        task.setErrorMessage(null);
        return finishTextStreamTerminal(task, MediaTaskStatus.PENDING.name(), true, usage);
    }

    private void restoreTextTurnContext(MediaTextGenerateRequest request) {
        if (request == null
                || StrUtil.isBlank(request.getAssistantNativeToolBindingsJson())
                || request.getMessages() == null
                || request.getMessages().stream()
                        .noneMatch(message -> message != null && "assistant".equals(message.getRole()))) return;
        applicationEventPublisher.publishEvent(
                new cn.tolim.righthand.application.core.media.event.MediaTextContextRestoringEvent(request));
    }

    private void publishCapturedTextTurn(RightHandMediaTask task) {
        if (task.getLiveTextTurn() == null) return;
        try {
            applicationEventPublisher.publishEvent(
                    new cn.tolim.righthand.application.core.media.event.MediaTextTurnCapturedEvent(
                            task.getId(),
                            task.getUserId(),
                            task.getBizTaskType(),
                            task.getBizTaskId(),
                            task.getProtocol(),
                            com.alibaba.fastjson2.JSON.toJSONString(task.getLiveTextTurn())));
        } catch (RuntimeException archiveFailure) {
            log.warn(
                    "Native text turn consumer failed, taskId={}, errorType={}",
                    task.getId(),
                    archiveFailure.getClass().getSimpleName());
        }
    }

    private void recordTextStreamProviderReceiptSafely(
            RightHandMediaTask task,
            String resultText,
            MediaTextGenerateRequest.TextMessageItem toolMessage,
            Map<String, Object> usage) {
        try {
            ProviderSubmitResult receipt = ProviderSubmitResult.builder()
                    .directText(resultText)
                    .toolMessage(toolMessage)
                    .usage(usage)
                    .build();
            mediaSubmissionReconciliationService.recordProviderReceipt(task, receipt);
        } catch (RuntimeException evidenceError) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.38",
                    task.getId(),
                    evidenceError.getClass().getSimpleName()));
        }
    }

    private boolean finishTextStreamSuccessSafely(
            RightHandMediaTask task, String resultText, Map<String, Object> usage, MediaTextStreamSink sink) {
        try {
            return finishTextStreamSuccess(task, resultText, usage);
        } catch (RuntimeException terminalError) {
            handleTextStreamTerminalUnknown(task, sink, terminalError);
            return false;
        }
    }

    private boolean finishTextStreamFailure(
            RightHandMediaTask task,
            String errorMessage,
            String responseJson,
            String expectedStatus,
            Map<String, Object> usage) {
        task.setStatus(MediaTaskStatus.FAILED.name());
        if (TaskErrorSnapshot.read(task.getErrorDetailJson()) == null) {
            task.setErrorDetailJson(TaskErrorSnapshot.write(ErrorNormalizer.normalize(
                    String.valueOf(task.getId()), null, task.getModelName(), -1, errorMessage)));
        }
        task.setErrorMessage(ProviderErrorSanitizer.safeMessage(
                errorMessage,
                Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3")));
        task.setResponseJson(responseJson);
        task.setResultText(null);
        return finishTextStreamTerminal(task, expectedStatus, false, usage);
    }

    private boolean finishTextStreamFailureSafely(
            RightHandMediaTask task,
            String errorMessage,
            String responseJson,
            String expectedStatus,
            Map<String, Object> usage,
            MediaTextStreamSink sink) {
        try {
            return finishTextStreamFailure(task, errorMessage, responseJson, expectedStatus, usage);
        } catch (RuntimeException terminalError) {
            handleTextStreamTerminalUnknown(task, sink, terminalError);
            return false;
        }
    }

    private void handleTextStreamTerminalUnknown(
            RightHandMediaTask task, MediaTextStreamSink sink, RuntimeException terminalError) {
        log.error(Messages.get(
                "log.application_core.media.service.impl.media_generation_service_impl.39",
                task.getId(),
                terminalError.getClass().getSimpleName()));
        finishInterruptedSubmission(task, terminalError);
        notifyTextFailureOrDetach(task, sink);
    }

    private void notifyTextFailureOrDetach(RightHandMediaTask task, MediaTextStreamSink sink) {
        if (MediaTaskStatus.FAILED.name().equals(task.getStatus()))
            safeNotifyTextSink(task.getId(), "failed", () -> sink.onFailed(task.getErrorMessage()));
        else safeNotifyTextSink(task.getId(), "detached", () -> sink.onDetached(task.getId()));
    }

    private boolean finishTextStreamFailureAfterProviderEntry(
            RightHandMediaTask task, boolean providerCallEntered, MediaTextStreamSink sink, Exception failure) {
        if (failure instanceof cn.tolim.righthand.application.core.media.provider.TextResponseValidationException
                || cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures.definitelyRejected(
                        task.getProtocol(), failure)) return false;
        if (!providerCallEntered
                || (!BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())
                        && !(failure
                                instanceof
                                cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope
                                        .OwnershipLostException))) {
            return false;
        }
        finishInterruptedSubmission(task, failure);
        notifyTextFailureOrDetach(task, sink);
        return true;
    }

    private void afterTextStreamTerminalCommitted(RightHandMediaTask task, boolean releaseSlot) {
        if (releaseSlot) {
            releaseTextStreamConcurrencySlotSafely(task);
        }
        publishTextTaskCompletedSafely(task);
        drainTextStreamQueueSafely(task);
    }

    private void releaseTextStreamConcurrencySlotSafely(RightHandMediaTask task) {
        try {
            concurrencyLimiter.release(task);
        } catch (RuntimeException releaseError) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.40",
                    task.getId(),
                    releaseError.getClass().getSimpleName()));
        }
    }

    private void drainTextStreamQueueSafely(RightHandMediaTask task) {
        try {
            drainQueue();
        } catch (RuntimeException drainError) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.41",
                    task.getId(),
                    drainError.getClass().getSimpleName()));
        }
    }

    private boolean finishTextStreamTerminal(
            RightHandMediaTask task, String expectedStatus, boolean businessSucceeded, Map<String, Object> usage) {
        task.setErrorDetailJson(TextFailureBillingPolicy.withObservedUsage(task.getErrorDetailJson(), usage));
        return Boolean.TRUE.equals(requiresNewTxTemplate.execute(status -> {
            LambdaUpdateWrapper<RightHandMediaTask> cas = new LambdaUpdateWrapper<>();
            cas.eq(RightHandMediaTask::getId, task.getId());
            cas.eq(RightHandMediaTask::getStatus, expectedStatus);
            cas.set(RightHandMediaTask::getStatus, task.getStatus());
            cas.set(RightHandMediaTask::getUpdateBy, task.getUserId() == null ? "" : String.valueOf(task.getUserId()));
            cas.set(RightHandMediaTask::getUpdateTime, new Date());
            if (rightHandMediaTaskMapper.update(null, cas) != 1) {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.42",
                        task.getId(),
                        expectedStatus,
                        task.getStatus()));
                return false;
            }

            boolean hasProviderUsage = ProviderUsageSupport.hasAnyProviderUsage(usage);
            boolean billingExempt = task.getBillingStatus() == null;
            boolean billingWon;
            if (billingExempt) {
                if (hasProviderUsage) {
                    persistUsageForExemptTask(task, usage);
                }
                billingWon = true;
            } else {
                boolean settleProviderCall = TextFailureBillingPolicy.shouldSettle(
                        businessSucceeded,
                        task.getUpstreamAcceptTime() != null,
                        task.getProtocol(),
                        task.getErrorDetailJson(),
                        usage);
                billingWon = settleProviderCall
                        ? billingFacadeService.settleBilling(task, usage)
                        : billingFacadeService.refundBilling(task);
                if (!businessSucceeded && settleProviderCall) {
                    log.info(Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.43", task.getId()));
                }
            }
            if (!billingWon) {
                RightHandMediaTask persisted = rightHandMediaTaskMapper.selectById(task.getId());
                if (persisted != null) {
                    task.setBillingStatus(persisted.getBillingStatus());
                    task.setFrozenAmount(persisted.getFrozenAmount());
                }
            }
            updateTaskWithPayloadArchive(task);
            return true;
        }));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MediaTaskResponse queryTask(Long taskId, boolean pollRemote) {
        RightHandMediaTask task = Optional.ofNullable(rightHandMediaTaskMapper.selectById(taskId))
                .orElseThrow(() -> new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1")));
        Long currentUserId = getCurrentUserIdSafe();
        if (currentUserId != null && task.getUserId() != null && !currentUserId.equals(task.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.44",
                    currentUserId,
                    task.getUserId(),
                    taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        return toResponse(task);
    }

    @Override
    @Transactional(readOnly = true)
    public MediaTaskResponse queryTaskByOwner(Long taskId, Long ownerUserId) {
        if (taskId == null || ownerUserId == null || ownerUserId <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        RightHandMediaTask task = rightHandMediaTaskMapper.selectOne(new LambdaQueryWrapper<RightHandMediaTask>()
                .eq(RightHandMediaTask::getId, taskId)
                .eq(RightHandMediaTask::getUserId, ownerUserId));
        if (task == null) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.45", ownerUserId, taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        return toResponse(task);
    }

    @Override
    public MediaTaskResponse queryTaskLocal(Long taskId) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        return task == null ? null : toResponse(task);
    }

    @Override
    public MediaTaskResponse queryTaskRefresh(Long taskId) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null) {
            return null;
        }
        if (MediaTaskStatus.PROCESSING.name().equals(task.getStatus())
                && StringUtils.isNotBlank(task.getProviderTaskId())) {
            refreshProcessingTask(task, true, false);
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                && StringUtils.isBlank(task.getOssUrl())
                && StringUtils.isNotBlank(task.getOriginUrl())) {
            try {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.46", taskId));
                persistOssIfNeeded(task);
                if (StringUtils.isNotBlank(task.getOssUrl())) {
                    updateTaskWithPayloadArchive(task);
                    publishOssPersistedEventSafely(task);
                }
            } catch (Exception ex) {
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.47",
                        taskId,
                        ex.getMessage()));
            }
        }
        return toResponse(task);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MediaBatchGenerateResponse batchGenerate(MediaBatchGenerateRequest request) {
        if (!LoginHelper.isLogin()) {
            log.info("batch media generate rejected: not login");
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.1"));
        }
        if (request == null || CollectionUtil.isEmpty(request.getItems())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.17"));
        }
        if (request.getItems().size() > maxBatchMediaSize) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.18"));
        }
        Long batchUserId = LoginHelper.getUserId();
        String batchId = IdUtil.fastSimpleUUID();
        Long userId = batchUserId;
        List<PreparedBatchUnit> prepared = new ArrayList<>(request.getItems().size());
        int ordinal = 0;
        for (MediaBatchGenerateRequest.BatchGenerateItem item : request.getItems()) {
            prepared.add(buildPreparedBatchUnit(item, batchId, userId, ordinal, request));
            ordinal++;
        }
        for (PreparedBatchUnit unit : prepared) {
            rightHandMediaTaskMapper.insert(unit.task());
            billingFacadeService.prepareBilling(unit.task(), unit.modelConfig(), unit.billingInput());
            fillUpdateInfo(unit.task());
            rightHandMediaTaskMapper.updateById(unit.task());
        }
        List<Long> taskIds = prepared.stream().map(u -> u.task().getId()).toList();
        Runnable scheduleSubmits = () -> {
            for (Long taskId : taskIds) {
                try {
                    threadPoolTaskExecutor.execute(() -> submitSingleTaskAsync(taskId));
                } catch (Exception rejectEx) {
                    log.warn(
                            Messages.get(
                                    "log.application_core.media.service.impl.media_generation_service_impl.48", taskId),
                            rejectEx);
                }
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    scheduleSubmits.run();
                }
            });
        } else {
            scheduleSubmits.run();
        }
        List<MediaTaskResponse> responses =
                prepared.stream().map(u -> toResponse(u.task())).toList();
        return MediaBatchGenerateResponse.builder()
                .batchId(batchId)
                .totalCount(responses.size())
                .tasks(responses)
                .build();
    }

    @Override
    public MediaBatchProgressResponse queryBatchProgress(MediaBatchProgressRequest request) {
        if (!LoginHelper.isLogin()) {
            log.info("batch media progress rejected: not login");
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.1"));
        }
        if (request == null || StringUtils.isBlank(request.getBatchId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.19"));
        }
        String batchId = request.getBatchId().trim();
        boolean pollRemote = request.getPollRemote() == null || Boolean.TRUE.equals(request.getPollRemote());
        Long userId = LoginHelper.getUserId();
        List<RightHandMediaTask> list = rightHandMediaTaskMapper.selectList(new LambdaQueryWrapper<RightHandMediaTask>()
                .eq(RightHandMediaTask::getBatchId, batchId)
                .eq(RightHandMediaTask::getUserId, userId)
                .orderByAsc(RightHandMediaTask::getId));
        if (CollectionUtil.isEmpty(list)) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.24"));
        }
        int total = list.size();
        int succeeded = 0;
        int failed = 0;
        for (RightHandMediaTask task : list) {
            if (MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())) {
                succeeded++;
            } else if (MediaTaskStatus.FAILED.name().equals(task.getStatus())) {
                failed++;
            }
        }
        int completed = succeeded + failed;
        int progressPercent = total > 0 ? completed * 100 / total : 0;
        boolean allDone = completed == total;
        List<MediaTaskResponse> responses = list.stream().map(this::toResponse).toList();
        return MediaBatchProgressResponse.builder()
                .batchId(batchId)
                .totalCount(total)
                .completedCount(completed)
                .succeededCount(succeeded)
                .failedCount(failed)
                .progressPercent(progressPercent)
                .allDone(allDone)
                .tasks(responses)
                .build();
    }

    @Override
    public int compensateProcessingTasks(int batchSize) {
        int fetchLimit = batchSize > 0 ? batchSize : DEFAULT_COMPENSATION_BATCH_SIZE;
        Date now = new Date();
        Date updateBefore = new Date(now.getTime() - COMPENSATION_MIN_SCAN_GAP_SECONDS * 1000L);
        List<RightHandMediaTask> candidates = rightHandMediaTaskMapper.selectTasksForCompensation(
                MediaTaskStatus.PROCESSING.name(), updateBefore, maxCompensationRetry, fetchLimit);
        if (candidates == null || candidates.isEmpty()) {
            return 0;
        }
        int handled = 0;
        for (RightHandMediaTask task : candidates) {
            if (!isCompensationDue(task, now)) {
                continue;
            }
            try {
                refreshProcessingTask(task, false);
                handled++;
            } catch (Exception ex) {
                log.warn("media compensation poll failed, taskId={}, error={}", task.getId(), ex.getMessage());
            }
        }
        return handled;
    }

    @Override
    public int drainQueuedCompensate(int batchSize) {
        int fetchLimit = batchSize > 0 ? batchSize : DEFAULT_COMPENSATION_BATCH_SIZE;
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(
                RightHandMediaTask::getId,
                RightHandMediaTask::getUserId,
                RightHandMediaTask::getModelName,
                RightHandMediaTask::getMediaType,
                RightHandMediaTask::getProtocol,
                RightHandMediaTask::getStatus,
                RightHandMediaTask::getCreateTime,
                RightHandMediaTask::getBizTaskType);
        wrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name());
        wrapper.and(w ->
                w.isNull(RightHandMediaTask::getNextPollTime).or().le(RightHandMediaTask::getNextPollTime, new Date()));
        wrapper.orderByAsc(RightHandMediaTask::getCreateTime, RightHandMediaTask::getId);
        wrapper.last("limit " + fetchLimit);
        List<RightHandMediaTask> candidates = rightHandMediaTaskMapper.selectList(wrapper);
        if (CollectionUtil.isEmpty(candidates)) {
            return 0;
        }
        int drained = 0;
        long nowMillis = System.currentTimeMillis();
        for (RightHandMediaTask candidate : candidates) {
            if (rejectUnsupportedQueuedVideo(candidate)) continue;
            String executionPermit = concurrencyLimiter.reserve(candidate);
            boolean canRun = executionPermit != null;
            if (!canRun) {
                if (isImageOrVideo(candidate)
                        && !BillingBudgetContext.isBudgetManagedBizTaskType(candidate.getBizTaskType())
                        && concurrencyLimiter.isReconciliationQueueWaitExpired(candidate, nowMillis)) {
                    taskCompletionService.cancelQueuedTask(
                            candidate.getId(), candidate.getUserId(), "上游通道核实超时，本次任务未提交，请稍后重试");
                }
                continue;
            }
            Long taskId = candidate.getId();
            Long userId = candidate.getUserId();
            String modelName = candidate.getModelName();
            try {
                threadPoolTaskExecutor.execute(() -> drainQueueSubmit(taskId, userId, modelName, executionPermit));
                drained++;
            } catch (Exception rejectEx) {
                log.warn(
                        Messages.get(
                                "log.application_core.media.service.impl.media_generation_service_impl.49", taskId),
                        rejectEx);
                concurrencyLimiter.abortReservation(executionPermit);
                break;
            }
        }
        if (drained > 0) {
            log.info(Messages.get("log.application_core.media.service.impl.media_generation_service_impl.50", drained));
        }
        return drained;
    }

    private static boolean isImageOrVideo(RightHandMediaTask task) {
        return MediaType.IMAGE.name().equals(task.getMediaType())
                || MediaType.VIDEO.name().equals(task.getMediaType());
    }

    @Override
    public int cancelQueuedVideoTasksForParent(Long parentTaskId, Long userId) {
        if (Objects.isNull(parentTaskId) || parentTaskId <= 0 || Objects.isNull(userId) || userId <= 0) {
            return 0;
        }
        long lowerBizTaskId;
        long upperBizTaskId;
        try {
            lowerBizTaskId = Math.multiplyExact(
                    parentTaskId,
                    cn.tolim.righthand.application.core.rps.queue.MediaGenFanInSupport.BIZ_SEQ_PARENT_FACTOR);
            upperBizTaskId = Math.addExact(
                    lowerBizTaskId,
                    cn.tolim.righthand.application.core.rps.queue.MediaGenFanInSupport.BIZ_SEQ_PARENT_FACTOR);
        } catch (ArithmeticException overflow) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.51", parentTaskId),
                    overflow);
            return 0;
        }

        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(RightHandMediaTask::getId);
        wrapper.eq(RightHandMediaTask::getUserId, userId);
        wrapper.eq(RightHandMediaTask::getMediaType, MediaType.VIDEO.name());
        wrapper.eq(RightHandMediaTask::getBizTaskType, STORYBOARD_VIDEO_GENERATE_BIZ_TYPE);
        wrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name());
        wrapper.and(scope -> scope.eq(RightHandMediaTask::getParentTaskId, parentTaskId)
                .or(legacy -> legacy.isNull(RightHandMediaTask::getParentTaskId)
                        .ge(RightHandMediaTask::getBizTaskId, lowerBizTaskId)
                        .lt(RightHandMediaTask::getBizTaskId, upperBizTaskId)));
        wrapper.orderByAsc(RightHandMediaTask::getId);
        List<RightHandMediaTask> queuedTasks = rightHandMediaTaskMapper.selectList(wrapper);
        int cancelledCount = 0;
        for (RightHandMediaTask queuedTask : queuedTasks) {
            if (taskCompletionService.cancelQueuedTask(queuedTask.getId(), userId, "用户取消，未提交")) {
                cancelledCount++;
            }
        }
        log.info(Messages.get(
                "log.application_core.media.service.impl.media_generation_service_impl.52",
                parentTaskId,
                cancelledCount));
        return cancelledCount;
    }

    @Override
    public int compensateOssPersistence(int batchSize) {
        int fetchLimit = batchSize > 0 ? batchSize : DEFAULT_COMPENSATION_BATCH_SIZE;
        Date readyBefore = new Date(System.currentTimeMillis() - OSS_COMPENSATION_READY_GAP_SECONDS * 1000L);
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(
                        RightHandMediaTask::getId,
                        RightHandMediaTask::getUserId,
                        RightHandMediaTask::getMediaType,
                        RightHandMediaTask::getStatus,
                        RightHandMediaTask::getModelName,
                        RightHandMediaTask::getProtocol,
                        RightHandMediaTask::getProviderRouteSnapshotJson,
                        RightHandMediaTask::getOriginUrl,
                        RightHandMediaTask::getOssUrl,
                        RightHandMediaTask::getOutputDurationSeconds,
                        RightHandMediaTask::getRequestJson,
                        RightHandMediaTask::getCallbackRecordId,
                        RightHandMediaTask::getCallbackCategory)
                .eq(RightHandMediaTask::getOssPending, 1)
                .le(RightHandMediaTask::getUpdateTime, readyBefore)
                .orderByAsc(RightHandMediaTask::getUpdateTime, RightHandMediaTask::getId)
                .last("limit " + fetchLimit);
        List<RightHandMediaTask> candidates = rightHandMediaTaskMapper.selectList(wrapper);
        if (candidates == null || candidates.isEmpty()) {
            return 0;
        }
        int handled = 0;
        for (RightHandMediaTask task : candidates) {
            try {
                persistOssIfNeeded(task);
                if (StringUtils.isBlank(task.getOssUrl())) {
                    updateOssCompensationFailure(task);
                    log.warn("oss persistence compensation still blank, taskId={}", task.getId());
                    continue;
                }
                publishOssPersistedEventSafely(task);
                tryInvokeGenResultCallback(task);
                handled++;
                log.info(
                        "oss persistence compensation succeeded, taskId={}, ossUrl={}", task.getId(), task.getOssUrl());
            } catch (Exception ex) {
                log.error(
                        "oss persistence compensation failed, taskId={}, error={}", task.getId(), ex.getMessage(), ex);
            }
        }
        return handled;
    }

    private void updateOssCompensationFailure(RightHandMediaTask task) {
        MediaTaskArchiveService.PreparedTerminalPayload preparedPayload = fillUpdateInfo(task);
        String errorMessage = StringUtils.defaultIfBlank(
                task.getErrorMessage(),
                Messages.get("error.application_core.media.service.impl.media_generation_service_impl.67"));
        LambdaUpdateWrapper<RightHandMediaTask> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(RightHandMediaTask::getId, task.getId());
        updateWrapper.eq(RightHandMediaTask::getOssPending, 1);
        updateWrapper.set(RightHandMediaTask::getRequestJson, task.getRequestJson());
        updateWrapper.set(RightHandMediaTask::getResponseJson, task.getResponseJson());
        updateWrapper.set(
                RightHandMediaTask::getErrorMessage, MediaTaskPayloadSanitizer.sanitizeForStorage(errorMessage));
        updateWrapper.set(RightHandMediaTask::getUpdateBy, task.getUpdateBy());
        updateWrapper.set(RightHandMediaTask::getUpdateTime, task.getUpdateTime());
        int rows = rightHandMediaTaskMapper.update(null, updateWrapper);
        if (rows > 0) {
            mediaTaskArchiveService.archiveAfterCommit(preparedPayload);
        }
    }

    @Override
    public boolean ensureOssPersisted(Long taskId) {
        if (Objects.isNull(taskId)) {
            return false;
        }
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (Objects.isNull(task)) {
            log.warn(Messages.get("log.application_core.media.service.impl.media_generation_service_impl.53", taskId));
            return false;
        }
        if (!MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())) {
            return false;
        }
        if (StringUtils.isNotBlank(task.getOssUrl())) {
            runtimeComposeResultArchive.ensureManifest(task);
            publishOssPersistedEventSafely(task);
            tryInvokeGenResultCallback(task);
            return true;
        }
        if (StringUtils.isBlank(task.getOriginUrl())) {
            log.warn(Messages.get("log.application_core.media.service.impl.media_generation_service_impl.54", taskId));
            return false;
        }
        try {
            persistOssIfNeeded(task);
            if (StringUtils.isBlank(task.getOssUrl())) {
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.55", taskId));
                return false;
            }
            publishOssPersistedEventSafely(task);
            requiresNewTxTemplate.executeWithoutResult(status -> updateTaskWithPayloadArchive(task));
            tryInvokeGenResultCallback(task);
            log.info(Messages.get("log.application_core.media.service.impl.media_generation_service_impl.56", taskId));
            return true;
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.57",
                            taskId,
                            ex.getMessage()),
                    ex);
            return false;
        }
    }

    private void publishOssPersistedEventSafely(RightHandMediaTask task) {
        try {
            applicationEventPublisher.publishEvent(
                    new MediaTaskOssPersistedEvent(this, task.getId(), task.getUserId()));
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.58",
                    task.getId(),
                    ex.getMessage()));
        }
    }

    private boolean handleSubmitResult(RightHandMediaTask task, ProviderSubmitResult submitResult) {
        if (submitResult == null) {
            task.setStatus(MediaTaskStatus.FAILED.name());
            task.setErrorMessage("Provider submit result empty");
            markEmptyTextResult(task);
            return closeFailedSubmitBilling(task, null);
        }
        task.setProviderTaskId(submitResult.getProviderTaskId());
        if (TaskErrorSnapshot.read(submitResult.getErrorDetailJson()) != null) {
            task.setErrorDetailJson(TextFailureBillingPolicy.withObservedUsage(
                    submitResult.getErrorDetailJson(), submitResult.getUsage()));
        }
        task.setResponseJson(submitResult.getRawResponse());
        if (MediaType.AUDIO.name().equals(task.getMediaType()) && submitResult.getDirectText() != null)
            task.setResultText(submitResult.getDirectText());
        if (StringUtils.isNotBlank(submitResult.getOssUrl())) {
            log.info("media submit succeeded (base64→OSS), taskId={}, protocol={}", task.getId(), task.getProtocol());
            recordSubmitHealthSuccess(task);
            task.setStatus(MediaTaskStatus.SUCCEEDED.name());
            task.setResponseJson(null);
            if (MediaType.IMAGE.name().equals(task.getMediaType()) && protectedImageEditRequest(task) != null) {
                task.setOriginUrl(submitResult.getOssUrl());
                task.setOssUrl(null);
                persistSubmitResultManifest(task, submitResult, false);
            } else {
                task.setOssUrl(submitResult.getOssUrl());
                persistSubmitResultManifest(task, submitResult, true);
                List<RightHandMediaResult> canonicalResults = selectOrderedTaskResults(task.getId());
                if (!canonicalResults.isEmpty()
                        && StringUtils.isNotBlank(canonicalResults.get(0).getOssUrl()))
                    task.setOssUrl(canonicalResults.get(0).getOssUrl());
            }
            task.setErrorMessage(null);
            if (Objects.nonNull(submitResult.getAudioDurationMs()) && submitResult.getAudioDurationMs() > 0) {
                task.setOutputDurationSeconds((long) Math.ceil(submitResult.getAudioDurationMs() / 1000.0));
            }
            Map<String, Object> usageData = buildImageSettleUsageForSubmit(task, submitResult);
            boolean billingWon = billingFacadeService.settleBilling(task, usageData);
            syncTerminalFieldsIfNeeded(task, billingWon);
            if (billingWon) {
                releaseConcurrency(task);
            }
            return billingWon;
        }
        if (StringUtils.isNotBlank(submitResult.getDirectUrl())) {
            log.info("media submit succeeded (URL), taskId={}, protocol={}", task.getId(), task.getProtocol());
            task.setOriginUrl(submitResult.getDirectUrl());
            persistSubmitResultManifest(task, submitResult, false);
            if (isLayerDecomposition(protectedImageEditRequest(task))) {
                try {
                    validateLayerManifestBeforeSettlement(task);
                } catch (LayerOutputInvalidException invalid) {
                    task.setStatus(MediaTaskStatus.FAILED.name());
                    task.setErrorMessage(invalid.getMessage());
                    task.setErrorDetailJson(TaskErrorSnapshot.write(
                            TaskErrorResult.of(TaskErrorCode.RESULT_INVALID, invalid.getMessage())));
                    rightHandMediaResultMapper.delete(new LambdaQueryWrapper<RightHandMediaResult>()
                            .eq(RightHandMediaResult::getTaskId, task.getId()));
                    return closeFailedSubmitBilling(task, null);
                }
            }
            recordSubmitHealthSuccess(task);
            task.setStatus(MediaTaskStatus.SUCCEEDED.name());
            task.setErrorMessage(null);
            Map<String, Object> usageData = buildImageSettleUsageForSubmit(task, submitResult);
            boolean billingWon = billingFacadeService.settleBilling(task, usageData);
            syncTerminalFieldsIfNeeded(task, billingWon);
            if (billingWon) {
                releaseConcurrency(task);
            }
            return billingWon;
        }
        if (StringUtils.isNotBlank(submitResult.getDirectText()) || submitResult.getToolMessage() != null) {
            task.setResponseJson(
                    cn.tolim.righthand.application.core.media.provider.impl.MinimaxH3ContextIrClient.PROTOCOL.equals(
                                    task.getProtocol())
                            ? submitResult.getRawResponse()
                            : null);
            if (submitResult.getToolMessage() != null) {
                try {
                    submitResult.getToolMessage().setContent(submitResult.getDirectText());
                    cn.tolim.righthand.application.core.media.provider.TextToolResultSupport.capture(
                            task, submitResult.getToolMessage());
                    publishCapturedTextTurn(task);
                } catch (ServiceException invalidToolResult) {
                    task.setStatus(MediaTaskStatus.FAILED.name());
                    task.setErrorMessage(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.68"));
                    return closeFailedSubmitBilling(task, submitResult.getUsage());
                }
            }
            log.info("media text submit succeeded directly, taskId={}, protocol={}", task.getId(), task.getProtocol());
            recordSubmitHealthSuccess(task);
            task.setStatus(MediaTaskStatus.SUCCEEDED.name());
            task.setResultText(submitResult.getDirectText());
            task.setErrorMessage(null);
            boolean billingWon = billingFacadeService.settleBilling(task, submitResult.getUsage());
            syncTerminalFieldsIfNeeded(task, billingWon);
            if (billingWon) {
                releaseConcurrency(task);
            }
            return billingWon;
        }
        if (StringUtils.isNotBlank(submitResult.getProviderTaskId())) {
            log.info(
                    "media submit accepted, taskId={}, providerTaskId={}",
                    task.getId(),
                    submitResult.getProviderTaskId());
            if (Integer.valueOf(202).equals(submitResult.getSubmissionHttpStatus())) {
                // Heart's durable queue accepted the generation. Keep the existing providerTaskId
                // as the Heart task id; the shared mediaTask.dispatch scheduler polls its state.
                taskDispatchService.initHeartAsyncSchedule(task);
            } else {
                AiModelConfigVo modelConfigForDispatch = resolveTaskModelConfig(task);
                if (modelConfigForDispatch != null) {
                    taskDispatchService.initDispatchSchedule(task, modelConfigForDispatch);
                } else {
                    task.setStatus(MediaTaskStatus.PROCESSING.name());
                }
            }
            return true;
        }
        task.setStatus(MediaTaskStatus.FAILED.name());
        if (isEmptyTextSubmitResult(task, submitResult)) {
            markEmptyTextResult(task);
            task.setErrorMessage(Messages.get("error.application_core.common.error.task_success_validator.1"));
            return closeFailedSubmitBilling(task, submitResult.getUsage());
        }
        if (StringUtils.isNotBlank(submitResult.getRawResponse())) {
            TaskErrorResult existing = TaskErrorSnapshot.read(task.getErrorDetailJson());
            TaskErrorResult recovery = existing == null
                    ? TokenDanceResponseMapper.recoveryErrorFromAudit(task.getProtocol(), submitResult.getRawResponse())
                    : null;
            if (recovery != null) {
                task.setErrorDetailJson(
                        TokenDanceResponseMapper.recoverySnapshot(task.getProtocol(), submitResult.getRawResponse()));
            }
            TaskErrorResult normalized = existing != null ? existing : recovery;
            if (normalized == null) {
                normalized = ErrorNormalizer.normalize(
                        Objects.toString(task.getId(), null),
                        null,
                        task.getModelName(),
                        -1,
                        submitResult.getRawResponse());
                task.setErrorDetailJson(TaskErrorSnapshot.write(normalized));
            }
            task.setErrorMessage(normalized.getUserMessage());
            modelHealthRecorder.recordFailure(task.getModelName(), task.getMediaType(), task.getErrorMessage());
            return closeFailedSubmitBilling(task, submitResult.getUsage());
        }
        task.setErrorMessage(
                Messages.get("error.application_core.media.service.impl.media_generation_service_impl.69"));
        modelHealthRecorder.recordFailure(task.getModelName(), task.getMediaType(), task.getErrorMessage());
        return closeFailedSubmitBilling(task, submitResult.getUsage());
    }

    private void persistSubmitResultManifest(
            RightHandMediaTask task, ProviderSubmitResult submitResult, boolean alreadyPersisted) {
        if (task != null
                && submitResult != null
                && MediaType.AUDIO.name().equals(task.getMediaType())
                && submitResult.getAudioOutputs() != null
                && !submitResult.getAudioOutputs().isEmpty()) {
            cn.tolim.righthand.application.core.media.provider.audio.AudioResultManifestSupport.persist(
                    task, submitResult.getAudioOutputs(), rightHandMediaResultMapper);
            return;
        }
        if (task == null || submitResult == null || !MediaType.IMAGE.name().equals(task.getMediaType())) {
            return;
        }
        if (submitResult.getImageOutputs() != null
                && !submitResult.getImageOutputs().isEmpty()) {
            int index = 0;
            for (ImageOutputItem output : submitResult.getImageOutputs()) {
                String url = output.getUrl();
                if (StringUtils.isBlank(url))
                    throw new ServiceException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.20"));
                rightHandMediaResultMapper.upsertTaskResult(
                        task.getId(),
                        index,
                        task.getMediaType(),
                        url,
                        task.getUserId() == null ? "" : String.valueOf(task.getUserId()));
                Map<String, Object> metadata = new LinkedHashMap<>();
                metadata.put("width", output.getWidth());
                metadata.put("height", output.getHeight());
                metadata.put("zIndex", output.getZIndex());
                metadata.put("name", output.getName());
                metadata.put("description", output.getDescription());
                metadata.put("boundingBox", output.getBoundingBox());
                metadata.put("outputFormat", output.getOutputFormat());
                if (output.getBackground() != null) metadata.put("background", output.getBackground());
                if (output.getTextRecognition() != null) metadata.put("textRecognition", output.getTextRecognition());
                rightHandMediaResultMapper.update(
                        null,
                        new LambdaUpdateWrapper<RightHandMediaResult>()
                                .eq(RightHandMediaResult::getTaskId, task.getId())
                                .eq(RightHandMediaResult::getResultIndex, index)
                                .set(
                                        RightHandMediaResult::getMetadataJson,
                                        com.alibaba.fastjson2.JSON.toJSONString(metadata)));
                index++;
            }
            return;
        }
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        if (StringUtils.isNotBlank(submitResult.getDirectUrl())) {
            ordered.add(submitResult.getDirectUrl().trim());
        }
        if (submitResult.getResultUrls() != null) {
            for (String url : submitResult.getResultUrls()) {
                if (StringUtils.isNotBlank(url)) ordered.add(url.trim());
            }
        }
        if (ordered.isEmpty() && StringUtils.isNotBlank(submitResult.getOssUrl())) {
            ordered.add(submitResult.getOssUrl().trim());
        }
        String operator = task.getUserId() == null ? "" : String.valueOf(task.getUserId());
        int index = 0;
        for (String url : ordered) {
            rightHandMediaResultMapper.upsertTaskResult(task.getId(), index, task.getMediaType(), url, operator);
            if (alreadyPersisted) {
                LambdaUpdateWrapper<RightHandMediaResult> update = new LambdaUpdateWrapper<>();
                update.eq(RightHandMediaResult::getTaskId, task.getId());
                update.eq(RightHandMediaResult::getResultIndex, index);
                update.isNull(RightHandMediaResult::getOssUrl);
                update.set(RightHandMediaResult::getOssUrl, url);
                rightHandMediaResultMapper.update(null, update);
            }
            index++;
        }
    }

    private boolean closeFailedSubmitBilling(RightHandMediaTask task, Map<String, Object> usage) {
        task.setErrorDetailJson(TextFailureBillingPolicy.withObservedUsage(task.getErrorDetailJson(), usage));
        boolean textTask = MediaType.TEXT.name().equals(task.getMediaType());
        boolean hasProviderUsage = ProviderUsageSupport.hasAnyProviderUsage(usage);
        if (textTask && task.getBillingStatus() == null) {
            if (hasProviderUsage) {
                persistUsageForExemptTask(task, usage);
            }
            releaseConcurrency(task);
            return true;
        }
        boolean settleProviderCall = textTask
                && TextFailureBillingPolicy.shouldSettle(
                        false,
                        task.getUpstreamAcceptTime() != null,
                        task.getProtocol(),
                        task.getErrorDetailJson(),
                        usage);
        boolean billingWon = settleProviderCall
                ? billingFacadeService.settleBilling(task, usage)
                : billingFacadeService.refundBilling(task);
        if (settleProviderCall) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.59", task.getId()));
        }
        syncTerminalFieldsIfNeeded(task, billingWon);
        if (billingWon) {
            releaseConcurrency(task);
        }
        return billingWon;
    }

    private boolean isEmptyTextSubmitResult(RightHandMediaTask task, ProviderSubmitResult result) {
        return MediaType.TEXT.name().equals(task.getMediaType())
                && StringUtils.isBlank(result.getProviderTaskId())
                && StringUtils.isBlank(result.getDirectText())
                && result.getToolMessage() == null
                && (result.getDirectText() != null
                        || StringUtils.isBlank(result.getRawResponse())
                        || isEmptyContentError(result.getRawResponse()));
    }

    private boolean isEmptyContentError(String message) {
        if (StringUtils.isBlank(message)) {
            return true;
        }
        String normalized = message.trim().toLowerCase(Locale.ROOT);
        return normalized.contains("响应内容为空")
                || normalized.contains("正文为空")
                || normalized.contains("content is empty")
                || normalized.contains("empty content");
    }

    private void markEmptyTextResult(RightHandMediaTask task) {
        if (MediaType.TEXT.name().equals(task.getMediaType())) {
            task.setErrorDetailJson(TaskErrorSnapshot.write(TaskSuccessValidator.validateText(null)));
        }
    }

    private void recordSubmitHealthSuccess(RightHandMediaTask task) {
        if (task.getTerminalTime() == null) {
            task.setTerminalTime(new Date());
        }
        Long latencyMs = Objects.nonNull(task.getCreateTime())
                ? System.currentTimeMillis() - task.getCreateTime().getTime()
                : null;
        modelHealthRecorder.recordSuccess(task.getModelName(), task.getMediaType(), latencyMs);
    }

    private boolean hasAnyImageUrl(ProviderTaskResult taskResult) {
        if (taskResult == null) {
            return false;
        }
        if (StringUtils.isNotBlank(taskResult.getResultUrl())) {
            return true;
        }
        if (taskResult.getResultUrls() != null && !taskResult.getResultUrls().isEmpty()) {
            return true;
        }
        return taskResult.getResultCount() != null && taskResult.getResultCount() > 0;
    }

    private Map<String, Object> buildImageSettleUsageForSubmit(
            RightHandMediaTask task, ProviderSubmitResult submitResult) {
        if (Objects.equals(task.getMediaType(), MediaType.AUDIO.name())) {
            return submitResult == null || submitResult.getUsage() == null
                    ? null
                    : new HashMap<>(submitResult.getUsage());
        }
        if (!Objects.equals(task.getMediaType(), MediaType.IMAGE.name())) {
            return null;
        }
        int actualCount = 0;
        if (submitResult != null) {
            if (submitResult.getResultCount() != null && submitResult.getResultCount() > 0) {
                actualCount = submitResult.getResultCount();
            } else if (submitResult.getResultUrls() != null
                    && !submitResult.getResultUrls().isEmpty()) {
                actualCount = submitResult.getResultUrls().size();
            } else if (StringUtils.isNotBlank(submitResult.getDirectUrl())
                    || StringUtils.isNotBlank(submitResult.getOssUrl())) {
                actualCount = 1;
            }
        }
        if (actualCount <= 0) {
            actualCount = 1;
        }
        Map<String, Object> usage = new HashMap<>();
        usage.put("actualImageCount", actualCount);
        usage.put("resultCount", actualCount);
        if (submitResult != null
                && submitResult.getImageOutputs() != null
                && !submitResult.getImageOutputs().isEmpty()) {
            usage.put(
                    "outputImagePixels",
                    submitResult.getImageOutputs().stream()
                            .map(item -> Math.multiplyExact((long) item.getWidth(), item.getHeight()))
                            .toList());
        }
        if (submitResult != null && submitResult.getUsage() != null) {
            usage.putAll(submitResult.getUsage());
        }
        return usage;
    }

    private void persistUsageForExemptTask(RightHandMediaTask task, Map<String, Object> usage) {
        BillingSnapshot snapshot = new BillingSnapshot();
        Integer inputTokens = usageInteger(usage, "input_tokens", "prompt_tokens");
        Integer outputTokens = usageInteger(usage, "output_tokens", "completion_tokens");
        boolean inputComplete = usageBoolean(usage, "input_usage_complete", inputTokens != null);
        boolean outputComplete = usageBoolean(usage, "output_usage_complete", outputTokens != null);
        snapshot.setActualInputTokens(inputTokens);
        snapshot.setActualOutputTokens(outputTokens);
        snapshot.setActualUncachedInputTokens(usageInteger(usage, "uncached_input_tokens"));
        snapshot.setActualCachedInputTokens(usageInteger(usage, "cached_input_tokens", "cache_read_input_tokens"));
        snapshot.setActualCacheWriteInputTokens(usageInteger(usage, "cache_write_input_tokens"));
        snapshot.setActualVisibleOutputTokens(usageInteger(usage, "visible_output_tokens"));
        snapshot.setActualReasoningTokens(usageInteger(usage, "reasoning_tokens"));
        snapshot.setHasAnyProviderUsage(true);
        snapshot.setInputUsageComplete(inputComplete);
        snapshot.setOutputUsageComplete(outputComplete);
        snapshot.setProviderUsageCaptured(
                usageBoolean(usage, "provider_usage_captured", inputComplete && outputComplete));
        snapshot.setInputTokenBucketsComplete(usageBoolean(usage, "input_token_buckets_complete", false));
        snapshot.setOutputTokenBucketsComplete(usageBoolean(usage, "output_token_buckets_complete", false));
        task.setBillingSnapshotJson(JSONUtil.toJsonStr(snapshot));
        log.info(Messages.get(
                "log.application_core.media.service.impl.media_generation_service_impl.60",
                task.getId(),
                task.getBizTaskId(),
                inputTokens,
                outputTokens,
                inputComplete,
                outputComplete));
    }

    private static Integer usageInteger(Map<String, Object> usage, String... keys) {
        if (usage == null || keys == null) {
            return null;
        }
        for (String key : keys) {
            Object value = usage.get(key);
            if (value == null) {
                continue;
            }
            try {
                long parsed =
                        value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
                return (int) Math.max(0L, Math.min(parsed, Integer.MAX_VALUE));
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static boolean usageBoolean(Map<String, Object> usage, String key, boolean defaultValue) {
        return usage != null && usage.containsKey(key)
                ? Boolean.parseBoolean(String.valueOf(usage.get(key)))
                : defaultValue;
    }

    private void refreshProcessingTask(RightHandMediaTask task, boolean failOnModelMissing) {
        refreshProcessingTask(task, failOnModelMissing, true);
    }

    private void refreshProcessingTask(RightHandMediaTask task, boolean failOnModelMissing, boolean incrementRetry) {
        refreshProcessingTaskCaptured(task, failOnModelMissing, incrementRetry);
    }

    private void refreshProcessingTaskCaptured(
            RightHandMediaTask task, boolean failOnModelMissing, boolean incrementRetry) {
        if (!MediaTaskStatus.PROCESSING.name().equals(task.getStatus())
                || StringUtils.isBlank(task.getProviderTaskId())) {
            return;
        }
        AiModelConfigVo modelConfig = taskConfigurationResolver.resolveForQuery(task);
        if (modelConfig == null) {
            if (failOnModelMissing) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.21"));
            }
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.61",
                    task.getId(),
                    task.getModelName(),
                    task.getProviderTaskId()));
            task.setErrorMessage(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.70"));
            updateTaskWithPayloadArchive(task);
            return;
        }
        ProviderTaskResult taskResult;
        try (var requestLog = cn.tolim.righthand.application.core.model.requestlog.ModelRequestLogCapture.task(task)) {
            if (Objects.equals(task.getMediaType(), MediaType.IMAGE.name())) {
                taskResult = getImageClient(task.getProtocol()).query(modelConfig, task.getProviderTaskId());
            } else if (Objects.equals(task.getMediaType(), MediaType.VIDEO.name())) {
                taskResult = getVideoClient(task.getProtocol()).query(modelConfig, task.getProviderTaskId());
            } else if (Objects.equals(task.getMediaType(), MediaType.AUDIO.name())) {
                taskResult = getAudioClientByProtocol(task.getProtocol()).query(modelConfig, task.getProviderTaskId());
            } else {
                taskResult = getTextClient(task.getProtocol()).query(modelConfig, task.getProviderTaskId());
            }
        }
        if (taskResult == null) {
            return;
        }
        if (!Boolean.TRUE.equals(taskResult.getQuerySuccessful())) {
            task.setStatus(MediaTaskStatus.PROCESSING.name());
            task.setErrorMessage(StringUtils.defaultIfBlank(
                    taskResult.getErrorMessage(),
                    Messages.get("error.application_core.media.provider.impl.agnes_video_provider_client.14")));
            task.setResponseJson(taskResult.getRawResponse());
            updateTaskWithPayloadArchive(task);
            return;
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(taskResult.getStatus())
                && Objects.equals(task.getMediaType(), MediaType.IMAGE.name())
                && !hasAnyImageUrl(taskResult)) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.62",
                    task.getId(),
                    task.getProtocol()));
            taskResult.setStatus(MediaTaskStatus.PROCESSING.name());
            taskResult.setQuerySuccessful(Boolean.FALSE);
            taskResult.setTerminalConfirmed(Boolean.FALSE);
            taskResult.setErrorMessage(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.71"));
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(taskResult.getStatus())
                && Objects.equals(task.getMediaType(), MediaType.VIDEO.name())
                && StringUtils.isBlank(taskResult.getResultUrl())) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.63",
                    task.getId(),
                    task.getProtocol()));
            taskResult.setStatus(MediaTaskStatus.PROCESSING.name());
            taskResult.setQuerySuccessful(Boolean.FALSE);
            taskResult.setTerminalConfirmed(Boolean.FALSE);
            taskResult.setErrorMessage(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.71"));
        }
        boolean terminal = MediaTaskStatus.SUCCEEDED.name().equals(taskResult.getStatus())
                || MediaTaskStatus.FAILED.name().equals(taskResult.getStatus());
        if (terminal) {
            if (!Boolean.TRUE.equals(taskResult.getTerminalConfirmed())) {
                task.setStatus(MediaTaskStatus.PROCESSING.name());
                task.setErrorMessage(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.72"));
                task.setResponseJson(taskResult.getRawResponse());
                updateTaskWithPayloadArchive(task);
                return;
            }
            taskCompletionService.completeTask(task.getId(), taskResult);
            if (MediaTaskStatus.SUCCEEDED.name().equals(taskResult.getStatus())) {
                ensureOssPersisted(task.getId());
            }
            return;
        }
        task.setResponseJson(taskResult.getRawResponse());
        task.setStatus(MediaTaskStatus.PROCESSING.name());
        if (incrementRetry) {
            int currentRetry = task.getRetryCount() == null ? 0 : task.getRetryCount();
            task.setRetryCount(Math.min(currentRetry + 1, maxCompensationRetry));
        }
        updateTaskWithPayloadArchive(task);
    }

    private boolean isCompensationDue(RightHandMediaTask task, Date now) {
        int backoffSeconds = resolveCompensationBackoffSeconds(task.getRetryCount());
        Date lastTouchTime = task.getUpdateTime() != null ? task.getUpdateTime() : task.getCreateTime();
        if (lastTouchTime == null) {
            return true;
        }
        long nextPollTimeMillis = lastTouchTime.getTime() + backoffSeconds * 1000L;
        return nextPollTimeMillis <= now.getTime();
    }

    private int resolveCompensationBackoffSeconds(Integer retryCount) {
        int retries = retryCount == null ? 0 : retryCount;
        if (retries <= 0) {
            return 5;
        }
        if (retries == 1) {
            return 10;
        }
        if (retries == 2) {
            return 20;
        }
        return 30;
    }

    private void tryInvokeGenResultCallback(RightHandMediaTask task) {
        if (!MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())) {
            return;
        }
        if (task.getCallbackRecordId() == null || StringUtils.isBlank(task.getCallbackCategory())) {
            return;
        }
        if (StringUtils.isBlank(task.getOssUrl())) {
            log.error(
                    "gen result callback skipped: ossUrl is blank, taskId={}, recordId={}, category={}, originUrl={}",
                    task.getId(),
                    task.getCallbackRecordId(),
                    task.getCallbackCategory(),
                    task.getOriginUrl());
            return;
        }
        try {
            genResultCallbackService.fillResultUrl(
                    task.getCallbackRecordId(), task.getOssUrl(), task.getCallbackCategory());
        } catch (Exception ex) {
            log.error(
                    "gen result callback failed, taskId={}, recordId={}, error={}",
                    task.getId(),
                    task.getCallbackRecordId(),
                    ex.getMessage(),
                    ex);
        }
    }

    private void persistOssIfNeeded(RightHandMediaTask task) {
        if (task == null
                || task.getId() == null
                || !MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())) return;
        if (redissonClient == null) throw new ServiceException("MEDIA_RESULT_PERSISTENCE_LOCK_UNAVAILABLE");
        org.redisson.api.RLock lock = redissonClient.getLock("right-hand:media:result:persist:" + task.getId());
        boolean locked = false;
        try {
            locked = lock.tryLock();
            if (!locked) return;
            requiresNewTxTemplate.executeWithoutResult(status -> persistCanonicalOssResult(task));
        } finally {
            if (locked && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private void persistCanonicalOssResult(RightHandMediaTask task) {
        RightHandMediaTask current = rightHandMediaTaskMapper.selectById(task.getId());
        task.setOssUrl(current == null ? null : current.getOssUrl());
        if (current == null || !MediaTaskStatus.SUCCEEDED.name().equals(current.getStatus())) return;
        if (StringUtils.isNotBlank(current.getOssUrl())) {
            task.setOutputDurationSeconds(current.getOutputDurationSeconds());
            return;
        }
        List<RightHandMediaResult> stored = selectOrderedTaskResults(task.getId());
        if (!stored.isEmpty() && stored.stream().allMatch(value -> StringUtils.isNotBlank(value.getOssUrl()))) {
            task.setOssUrl(stored.get(0).getOssUrl());
            if (stored.get(0).getDurationSeconds() != null) {
                task.setOutputDurationSeconds(stored.get(0).getDurationSeconds().longValue());
            }
        } else {
            persistOssIfNeededLocked(task);
        }
        if (StringUtils.isBlank(task.getOssUrl())) return;
        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaTask::getId, task.getId())
                .eq(RightHandMediaTask::getStatus, MediaTaskStatus.SUCCEEDED.name())
                .and(empty -> empty.isNull(RightHandMediaTask::getOssUrl).or().eq(RightHandMediaTask::getOssUrl, ""))
                .set(RightHandMediaTask::getOssUrl, task.getOssUrl())
                .set(
                        task.getOutputDurationSeconds() != null,
                        RightHandMediaTask::getOutputDurationSeconds,
                        task.getOutputDurationSeconds())
                .set(RightHandMediaTask::getErrorMessage, null)
                .set(RightHandMediaTask::getUpdateTime, new Date());
        rightHandMediaTaskMapper.update(null, update);
        RightHandMediaTask winner = rightHandMediaTaskMapper.selectById(task.getId());
        task.setOssUrl(winner == null ? null : winner.getOssUrl());
        if (winner != null) {
            task.setOutputDurationSeconds(winner.getOutputDurationSeconds());
            task.setErrorMessage(winner.getErrorMessage());
        }
    }

    private void persistOssIfNeededLocked(RightHandMediaTask task) {
        if (!MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus()) || StringUtils.isBlank(task.getOriginUrl())) {
            return;
        }
        if (StringUtils.isNotBlank(task.getOssUrl())) {
            return;
        }
        try {
            MediaImageGenerateRequest editRequest = protectedImageEditRequest(task);
            if (editRequest != null) {
                persistProtectedImageResults(task, editRequest);
                return;
            }
            if (MediaType.IMAGE.name().equals(task.getMediaType())
                    && selectOrderedTaskResults(task.getId()).size() > 1) {
                persistOrderedImageResults(task);
                return;
            }
            byte[] bytes = downloadOriginBytesWithRetry(task);
            String suffix = detectSuffix(task.getOriginUrl(), task);
            String contentType = resolveContentType(task, suffix);
            UploadResult uploadResult = OssFactory.instance().uploadSuffix(bytes, suffix, contentType);
            task.setOssUrl(uploadResult.getUrl());
            Integer durationSeconds = resolveOutputDurationSeconds(task, bytes);
            upsertResultRecord(task, contentType, bytes.length, durationSeconds);
        } catch (Exception ex) {
            task.setOssUrl(null);
            log.error(
                    "media persist upload failed, taskId={}, originUrl={}, error={}",
                    task.getId(),
                    task.getOriginUrl(),
                    ex.getMessage(),
                    ex);
            String reason = ex.getClass().getSimpleName() + ": " + StringUtils.defaultString(ex.getMessage(), "");
            if (reason.length() > 240) {
                reason = reason.substring(0, 240);
            }
            task.setErrorMessage(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.73", reason));
        }
    }

    private byte[] downloadOriginBytesWithRetry(RightHandMediaTask task) {
        return downloadOriginBytesWithRetry(task, task.getOriginUrl());
    }

    private byte[] downloadOriginBytesWithRetry(RightHandMediaTask task, String originUrl) {
        final int maxAttempts = 3;
        final int connTimeoutMs = 30_000;
        final int readTimeoutMs = 60_000;
        final long[] backoffMs = {0L, 1500L, 3000L};
        AiModelConfigVo modelConfig = resolveTaskModelConfig(task);
        Exception lastEx = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            if (backoffMs[attempt - 1] > 0L) {
                try {
                    Thread.sleep(backoffMs[attempt - 1]);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.22"),
                            ie);
                }
            }
            try {
                byte[] bytes = isTokenDanceAudioTask(task, modelConfig)
                        ? TokenDancePublicMediaDownloader.download(originUrl, connTimeoutMs, readTimeoutMs)
                        : downloadOriginBytesFollowingRedirects(
                                originUrl,
                                modelConfig,
                                task.getId(),
                                task.getModelName(),
                                connTimeoutMs,
                                readTimeoutMs);
                if (attempt > 1) {
                    log.info(Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.64",
                            task.getId(),
                            attempt,
                            bytes.length));
                }
                return bytes;
            } catch (Exception ex) {
                lastEx = ex;
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.65",
                        task.getId(),
                        attempt,
                        maxAttempts,
                        ex.getClass().getSimpleName()));
            }
        }
        throw new RuntimeException(
                Messages.get("error.application_core.media.service.impl.media_generation_service_impl.23"), lastEx);
    }

    private static boolean isTokenDanceAudioTask(RightHandMediaTask task, AiModelConfigVo modelConfig) {
        return task != null
                && Objects.equals(MediaType.AUDIO.name(), task.getMediaType())
                && modelConfig != null
                && "tokendance".equalsIgnoreCase(modelConfig.getProviderCode());
    }

    static byte[] downloadOriginBytesFollowingRedirects(
            String originUrl,
            AiModelConfigVo modelConfig,
            Long taskId,
            String modelCode,
            int connectionTimeoutMs,
            int readTimeoutMs) {
        OriginDownloadSource source = resolveOriginDownloadSource(originUrl);
        String currentUrl = source.url();
        Set<String> visited = new HashSet<>();
        int redirectCount = 0;
        boolean initialRequest = true;
        while (true) {
            if (!visited.add(currentUrl)) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.24"));
            }
            HttpRequest request = source.managedStorage()
                    ? HttpRequest.get(currentUrl)
                    : buildOriginDownloadRequest(currentUrl, modelConfig, taskId, modelCode, initialRequest);
            try (HttpResponse response = request.setConnectionTimeout(connectionTimeoutMs)
                    .setReadTimeout(readTimeoutMs)
                    .setFollowRedirects(false)
                    .execute()) {
                int status = response.getStatus();
                if (isRedirectStatus(status)) {
                    if (redirectCount >= ORIGIN_DOWNLOAD_MAX_REDIRECTS) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.25"));
                    }
                    String location = response.header("Location");
                    if (StringUtils.isBlank(location)) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.26"));
                    }
                    currentUrl = resolveRedirectUrl(currentUrl, location);
                    redirectCount++;
                    initialRequest = false;
                    continue;
                }
                if (!response.isOk()) {
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.27"));
                }
                byte[] bytes = response.bodyBytes();
                if (bytes == null || bytes.length == 0) {
                    throw new RuntimeException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.28"));
                }
                return bytes;
            }
        }
    }

    private static HttpRequest buildOriginDownloadRequest(
            String originUrl, AiModelConfigVo modelConfig, Long taskId, String modelCode, boolean initialRequest) {
        String safeUrl = requireHttpUrl(originUrl);
        HttpRequest request = HttpRequest.get(safeUrl);
        if (!resultDownloadRequiresAuth(modelConfig)) {
            return request;
        }
        if (modelConfig == null || StringUtils.isBlank(modelConfig.getApiKey())) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.66", taskId, modelCode));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.29"));
        }
        boolean sameGatewayOrigin = sameOrigin(safeUrl, modelConfig.getBaseUrl());
        if (initialRequest && !sameGatewayOrigin) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.67", taskId, modelCode));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.30"));
        }
        if (!sameGatewayOrigin) {
            return request;
        }
        String authHeader = StringUtils.defaultIfBlank(modelConfig.getAuthHeader(), HttpConstants.HEADER_AUTHORIZATION);
        String authPrefix =
                modelConfig.getAuthPrefix() == null ? HttpConstants.AUTH_BEARER_PREFIX : modelConfig.getAuthPrefix();
        return request.header(authHeader, authPrefix + modelConfig.getApiKey(), true);
    }

    private static boolean isRedirectStatus(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private static String resolveRedirectUrl(String currentUrl, String location) {
        try {
            URI resolved = URI.create(currentUrl).resolve(location.trim());
            return requireHttpUrl(resolved.toString());
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.31"));
        }
    }

    private static String requireHttpUrl(String value) {
        if (StringUtils.isBlank(value)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.32"));
        }
        try {
            URI uri = URI.create(value.trim());
            String scheme = uri.getScheme();
            if (!("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    || StringUtils.isBlank(uri.getHost())) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.32"));
            }
            return uri.toString();
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.32"));
        }
    }

    private static boolean resultDownloadRequiresAuth(AiModelConfigVo modelConfig) {
        if (modelConfig == null) {
            return false;
        }
        com.fasterxml.jackson.databind.JsonNode capability =
                ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        return capability != null
                && capability
                        .path(ConfigurableAsyncMediaConstants.CAPABILITY_RESULT_DOWNLOAD_REQUIRES_AUTH)
                        .asBoolean(false);
    }

    private static boolean sameOrigin(String firstUrl, String secondUrl) {
        if (StringUtils.isAnyBlank(firstUrl, secondUrl)) {
            return false;
        }
        try {
            URI first = URI.create(firstUrl.trim());
            URI second = URI.create(secondUrl.trim());
            String firstScheme = first.getScheme();
            String secondScheme = second.getScheme();
            if (!("http".equalsIgnoreCase(firstScheme) || "https".equalsIgnoreCase(firstScheme))
                    || !("http".equalsIgnoreCase(secondScheme) || "https".equalsIgnoreCase(secondScheme))) {
                return false;
            }
            return StringUtils.equalsIgnoreCase(firstScheme, secondScheme)
                    && StringUtils.equalsIgnoreCase(first.getHost(), second.getHost())
                    && effectivePort(first) == effectivePort(second);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() >= 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private Integer resolveOutputDurationSeconds(RightHandMediaTask task, byte[] bytes) {
        if (!Objects.equals(MediaType.VIDEO.name(), task.getMediaType())) {
            return null;
        }
        if (Objects.nonNull(task.getOutputDurationSeconds()) && task.getOutputDurationSeconds() > 0) {
            return task.getOutputDurationSeconds().intValue();
        }
        Integer durationMs = VideoDurationProber.probeDurationMs(bytes);
        if (Objects.isNull(durationMs) || durationMs <= 0) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.68",
                    task.getId(),
                    bytes.length));
            return null;
        }
        int seconds = (int) Math.ceil(durationMs / (double) MILLIS_PER_SECOND);
        task.setOutputDurationSeconds((long) seconds);
        log.info(Messages.get(
                "log.application_core.media.service.impl.media_generation_service_impl.69",
                task.getId(),
                durationMs,
                seconds));
        return seconds;
    }

    private void upsertResultRecord(RightHandMediaTask task, String mimeType, long fileSize, Integer durationSeconds) {
        String operator = task.getUserId() == null ? "" : String.valueOf(task.getUserId());
        rightHandMediaResultMapper.upsertTaskResult(
                task.getId(), 0, task.getMediaType(), task.getOriginUrl(), operator);
        LambdaUpdateWrapper<RightHandMediaResult> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandMediaResult::getTaskId, task.getId())
                .eq(RightHandMediaResult::getResultIndex, 0)
                .and(empty ->
                        empty.isNull(RightHandMediaResult::getOssUrl).or().eq(RightHandMediaResult::getOssUrl, ""))
                .set(RightHandMediaResult::getOssUrl, task.getOssUrl())
                .set(RightHandMediaResult::getMimeType, mimeType)
                .set(RightHandMediaResult::getFileSize, fileSize)
                .set(durationSeconds != null, RightHandMediaResult::getDurationSeconds, durationSeconds)
                .set(RightHandMediaResult::getUpdateBy, operator)
                .set(RightHandMediaResult::getUpdateTime, new Date());
        rightHandMediaResultMapper.update(null, update);
        RightHandMediaResult winner =
                rightHandMediaResultMapper.selectOne(new LambdaQueryWrapper<RightHandMediaResult>()
                        .eq(RightHandMediaResult::getTaskId, task.getId())
                        .eq(RightHandMediaResult::getResultIndex, 0));
        if (winner == null || StringUtils.isBlank(winner.getOssUrl()))
            throw new ServiceException("MEDIA_RESULT_PERSISTENCE_UNCONFIRMED");
        task.setOssUrl(winner.getOssUrl());
        if (winner.getDurationSeconds() != null)
            task.setOutputDurationSeconds(winner.getDurationSeconds().longValue());
    }

    private String detectSuffix(String url, RightHandMediaTask task) {
        String mediaType = task == null ? null : task.getMediaType();

        if (Objects.equals(mediaType, MediaType.AUDIO.name())) {
            String reqFormat = normalizeAudioFormat(extractAudioFormatFromRequest(task));
            if (StringUtils.isNotBlank(reqFormat)) {
                return "." + reqFormat;
            }
        }

        if (StringUtils.isNotBlank(url) && url.contains(".")) {
            int idx = url.lastIndexOf('.');
            if (idx > 0 && idx < url.length() - 1) {
                String suffix = url.substring(idx);
                int q = suffix.indexOf('?');
                if (q > 0) {
                    suffix = suffix.substring(0, q);
                }
                if (Objects.equals(mediaType, MediaType.AUDIO.name())) {
                    String normalized = normalizeAudioFormat(suffix);
                    if (StringUtils.isNotBlank(normalized) && normalized.length() > 0 && normalized.length() <= 8) {
                        return "." + normalized;
                    }
                } else if (Objects.equals(mediaType, MediaType.IMAGE.name())) {
                    String s = suffix.toLowerCase();
                    if (".png".equals(s)
                            || ".jpg".equals(s)
                            || ".jpeg".equals(s)
                            || ".webp".equals(s)
                            || ".gif".equals(s)
                            || ".bmp".equals(s)) {
                        return s;
                    }
                } else if (Objects.equals(mediaType, MediaType.VIDEO.name())) {
                    String s = suffix.toLowerCase();
                    if (".mp4".equals(s)
                            || ".mov".equals(s)
                            || ".webm".equals(s)
                            || ".mkv".equals(s)
                            || ".avi".equals(s)
                            || ".m4v".equals(s)) {
                        return s;
                    }
                } else if (suffix.length() <= 8) {
                    return suffix;
                }
            }
        }

        if (Objects.equals(mediaType, MediaType.IMAGE.name())) {
            return ".png";
        }
        if (Objects.equals(mediaType, MediaType.AUDIO.name())) {
            return ".mp3";
        }
        return ".mp4";
    }

    private String resolveContentType(RightHandMediaTask task, String suffix) {
        String mediaType = task == null ? null : task.getMediaType();
        if (Objects.equals(mediaType, MediaType.IMAGE.name())) {
            return "image/png";
        }
        if (Objects.equals(mediaType, MediaType.AUDIO.name())) {
            String normalized = normalizeAudioFormat(suffix);
            if (StringUtils.isBlank(normalized)) {
                return "audio/mpeg";
            }
            switch (normalized) {
                case "mp3":
                    return "audio/mpeg";
                case "wav":
                    return "audio/wav";
                case "pcm":
                    return "audio/x-pcm";
                case "ogg":
                case "opus":
                    return "audio/ogg";
                case "m4a":
                    return "audio/mp4";
                case "aac":
                    return "audio/aac";
                default:
                    return "audio/mpeg";
            }
        }
        return "video/mp4";
    }

    private String extractAudioFormatFromRequest(RightHandMediaTask task) {
        if (task == null || StringUtils.isBlank(task.getRequestJson())) {
            return null;
        }
        try {
            cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest req =
                    cn.hutool.json.JSONUtil.toBean(
                            task.getRequestJson(),
                            cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest.class);
            return req == null ? null : req.getAudioFormat();
        } catch (Exception ex) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.70",
                    task.getId(),
                    ex.getMessage()));
            return null;
        }
    }

    private String normalizeAudioFormat(String raw) {
        if (StringUtils.isBlank(raw)) {
            return null;
        }
        String s = raw.trim();
        if (s.startsWith(".")) {
            s = s.substring(1);
        }
        int q = s.indexOf('?');
        if (q > 0) {
            s = s.substring(0, q);
        }
        s = s.toLowerCase();
        if ("ogg_opus".equals(s) || "oggopus".equals(s)) {
            return "opus";
        }
        return s;
    }

    private ImageProviderClient getImageClient(String protocol) {
        List<ImageProviderClient> candidates = imageProviderClients.stream()
                .filter(it -> it.supportsProtocol(protocol))
                .toList();
        ImageProviderClient client = candidates.size() == 1 ? candidates.get(0) : null;
        if (client == null) {
            throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(Messages.get(
                    "error.application_core.media.service.impl.media_generation_service_impl.74", protocol));
        }
        return client;
    }

    private VideoProviderClient getVideoClient(String protocol) {
        List<VideoProviderClient> candidates = videoProviderClients.stream()
                .filter(it -> it.supportsProtocol(protocol))
                .toList();
        VideoProviderClient client = candidates.size() == 1 ? candidates.get(0) : null;
        if (client == null) {
            throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(Messages.get(
                    "error.application_core.media.service.impl.media_generation_service_impl.75", protocol));
        }
        return client;
    }

    private TextProviderClient getTextClient(String protocol) {
        List<TextProviderClient> candidates = textProviderClients.stream()
                .filter(it -> it.supportsProtocol(protocol))
                .toList();
        TextProviderClient client = candidates.size() == 1 ? candidates.get(0) : null;
        if (client == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.33"));
        }
        return cn.tolim.righthand.application.core.media.security.ConfidentialTextProviderClient.wrap(client);
    }

    private cn.tolim.righthand.application.core.media.provider.AudioProviderClient getAudioClientByProtocol(
            String protocol) {
        if (StringUtils.isBlank(protocol)) {
            throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.3"));
        }
        List<cn.tolim.righthand.application.core.media.provider.AudioProviderClient> candidates =
                audioProviderClients.stream()
                        .filter(it -> it.supportsProtocol(protocol))
                        .toList();
        cn.tolim.righthand.application.core.media.provider.AudioProviderClient client =
                candidates.size() == 1 ? candidates.get(0) : null;
        if (client == null) {
            throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(Messages.get(
                    "error.application_core.media.service.impl.media_generation_service_impl.76", protocol));
        }
        return client;
    }

    private <T> T resolveByProviderCode(
            List<T> clients, AiModelConfigVo modelConfig, java.util.function.BiPredicate<T, String> matcher) {
        String providerCode = modelConfig == null ? null : modelConfig.getProviderCode();
        if (StringUtils.isBlank(providerCode)) {
            return null;
        }
        List<T> hit =
                clients.stream().filter(it -> matcher.test(it, providerCode)).toList();
        if (hit.size() == 1) {
            return hit.get(0);
        }
        if (hit.size() > 1) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.71",
                    providerCode,
                    hit.size()));
            throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_service_impl.3"));
        }
        return null;
    }

    private VideoProviderClient resolveVideoClient(String requestModel, AiModelConfigVo modelConfig) {
        if (modelConfig != null
                && cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes.isHeart(
                        modelConfig.getInvocationMode())) {
            // HEART models are submitted through the Heart gateway, never through a legacy vendor client.
            return cn.tolim.righthand.application.core.media.provider.HeartMediaRuntimeClients.video(
                    modelConfig.getProtocol());
        }
        if (modelConfig != null && StringUtils.isNotBlank(modelConfig.getCapabilityCode()))
            return getVideoClient(modelConfig.getProtocol());
        VideoProviderClient byProviderCode =
                resolveByProviderCode(videoProviderClients, modelConfig, VideoProviderClient::supportsProviderCode);
        if (byProviderCode != null) {
            return byProviderCode;
        }
        String protocol = modelConfig == null ? null : modelConfig.getProtocol();
        if (StringUtils.isNotBlank(protocol)) {
            List<VideoProviderClient> byProtocol = videoProviderClients.stream()
                    .filter(it -> it.supportsProtocol(protocol))
                    .toList();
            if (byProtocol.size() == 1) {
                return byProtocol.get(0);
            }
        }
        log.error(Messages.get(
                "log.application_core.media.service.impl.media_generation_service_impl.72",
                modelConfig == null ? null : modelConfig.getProviderCode(),
                protocol));
        throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(
                Messages.get("error.application_core.agent.agent_model_resolver.2"));
    }

    private ImageProviderClient resolveImageClient(String requestModel, AiModelConfigVo modelConfig) {
        if (modelConfig != null
                && cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes.isHeart(
                        modelConfig.getInvocationMode())) {
            // HEART models are submitted through the Heart gateway, never through a legacy vendor client.
            return cn.tolim.righthand.application.core.media.provider.HeartMediaRuntimeClients.image(
                    modelConfig.getProtocol());
        }
        if (modelConfig != null && StringUtils.isNotBlank(modelConfig.getCapabilityCode()))
            return getImageClient(modelConfig.getProtocol());
        ImageProviderClient byProviderCode =
                resolveByProviderCode(imageProviderClients, modelConfig, ImageProviderClient::supportsProviderCode);
        if (byProviderCode != null) {
            return byProviderCode;
        }
        String protocol = modelConfig == null ? null : modelConfig.getProtocol();
        if (StringUtils.isNotBlank(protocol)) {
            List<ImageProviderClient> byProtocol = imageProviderClients.stream()
                    .filter(it -> it.supportsProtocol(protocol))
                    .toList();
            if (byProtocol.size() == 1) {
                return byProtocol.get(0);
            }
        }
        log.error(Messages.get(
                "log.application_core.media.service.impl.media_generation_service_impl.73",
                modelConfig == null ? null : modelConfig.getProviderCode(),
                protocol));
        throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(
                Messages.get("error.application_core.agent.agent_model_resolver.2"));
    }

    private TextProviderClient resolveTextClient(String requestModel, AiModelConfigVo modelConfig) {
        if (modelConfig != null && StringUtils.isNotBlank(modelConfig.getCapabilityCode()))
            return getTextClient(modelConfig.getProtocol());
        String protocol = modelConfig == null ? null : modelConfig.getProtocol();
        if (StringUtils.isNotBlank(protocol)) {
            List<TextProviderClient> byProtocol = textProviderClients.stream()
                    .filter(it -> it.supportsProtocol(protocol))
                    .toList();
            if (byProtocol.size() == 1) {
                return cn.tolim.righthand.application.core.media.security.ConfidentialTextProviderClient.wrap(
                        byProtocol.get(0));
            }
        }

        String effectiveModel =
                cn.tolim.righthand.application.core.media.provider.ModelCodeResolver.resolveUpstreamModel(
                        modelConfig, requestModel);
        if (StringUtils.isNotBlank(effectiveModel)) {
            List<TextProviderClient> byModel = textProviderClients.stream()
                    .filter(it -> it.supportsModel(effectiveModel))
                    .toList();
            if (byModel.size() == 1) {
                return cn.tolim.righthand.application.core.media.security.ConfidentialTextProviderClient.wrap(
                        byModel.get(0));
            }
        }

        return getTextClient(DEFAULT_TEXT_PROTOCOL);
    }

    private static void requirePureMediaValidation(Runnable validation) {
        try {
            validation.run();
        } catch (ServiceException rejected) {
            if (MediaPreparationErrorCode.read(rejected.getDetailMessage()) != null
                    || StringUtils.isNotBlank(rejected.getTaskErrorJson())) {
                throw rejected;
            }
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(StringUtils.defaultIfBlank(
                    rejected.getMessage(),
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.77")));
        } catch (RuntimeException rejected) {
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.77"));
        }
    }

    private void validatePrompt(String prompt) {
        if (StringUtils.isBlank(prompt)) {
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_EMPTY,
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.7"));
        }
    }

    private void validatePromptForModel(AiModelConfigVo modelConfig, String prompt) {
        if (modelConfig != null && Boolean.FALSE.equals(modelConfig.getSupportsTextInput())) {
            if (StringUtils.isNotBlank(prompt)) {
                throw TaskErrorPresentation.fromCode(
                        TaskErrorCode.USER_INPUT_INVALID,
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.78"));
            }
            return;
        }
        if (modelConfig != null && StringUtils.isBlank(prompt)) {
            JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
            if (capability != null && capability.path("promptOptional").asBoolean(false)) return;
        }
        validatePrompt(prompt);
    }

    private boolean isLipSyncRequest(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (modelConfig != null
                && ("lip_sync".equalsIgnoreCase(modelConfig.getGenerateMode())
                        || "lip_sync".equalsIgnoreCase(modelConfig.getCapabilityCode()))) {
            return true;
        }
        if (request != null && "lip_sync".equalsIgnoreCase(request.getCapabilityCode())) {
            return true;
        }
        if (request == null) {
            return false;
        }
        Map<String, Object> options = request.getOptions();
        if (options == null || options.isEmpty()) {
            return false;
        }
        boolean hasVideo = options.containsKey("video_url");
        boolean hasDriver = options.containsKey("audio_url") || StrUtil.isNotBlank(request.getPrompt());
        return hasVideo && hasDriver;
    }

    static void validateMinReferenceImages(AiModelConfigVo modelConfig, int actualCount) {
        if (modelConfig == null) {
            return;
        }
        int min = cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter.readMinFromCapabilityJson(
                modelConfig.getCapabilityJson());
        if (min > 0 && actualCount < min) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.74",
                    modelConfig.getModelCode(),
                    min,
                    actualCount));
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.media.provider.kling_video_request_builder.11", min));
        }
    }

    private static int countImageRequestReferenceImages(MediaImageGenerateRequest request) {
        if (request == null) {
            return 0;
        }
        int count = countUrlList(
                request.getOptions() == null ? null : request.getOptions().get("referenceImages"));
        if (count == 0 && StringUtils.isNotBlank(request.getReferenceImageUrl())) {
            count = 1;
        }
        return count;
    }

    private static boolean hasUnverifiedImageInputs(MediaImageGenerateRequest request) {
        if (request == null || countImageRequestReferenceImages(request) == 0) return false;
        int additional = countUrlList(
                request.getOptions() == null ? null : request.getOptions().get("referenceImages"));
        if (additional > 0) return true;
        if (StringUtils.isBlank(request.getReferenceImageUrl())) return false;
        var trusted = request.getAuthorizedReferenceImage();
        if (trusted == null) return true;
        cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.authorizedDimensions(
                request, false, "原图");
        return false;
    }

    static int countVideoRequestReferenceImages(MediaVideoGenerateRequest request) {
        if (request == null) {
            return 0;
        }
        int count = 0;
        if (StringUtils.isNotBlank(request.getImageUrl())) {
            count++;
        }
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            for (String key : new String[] {"lastFrameImageUrl", "endImageUrl", "end_image_url"}) {
                Object value = options.get(key);
                if (value != null && StringUtils.isNotBlank(String.valueOf(value))) {
                    count++;
                    break;
                }
            }
            count += countUrlList(options.get("referenceImages"));
            count += countUrlList(options.get("images"));
            count += countUrlList(options.get("keyImages"));
            count += countUrlList(options.get("key_images"));
            count += countUrlList(options.get("image_settings"));
            count += countUrlList(options.get("imageSettings"));
        }
        return count;
    }

    static void validateVideoRequestReferenceInputs(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (modelConfig != null
                && KlingConstants.PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(modelConfig.getProviderCode()))) {
            KlingVideoRequestBuilder.validateRequestInputs(modelConfig, request);
            return;
        }
        validateMinReferenceImages(modelConfig, countVideoRequestReferenceImages(request));
    }

    static void validateVideoProviderContract(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        validateVideoProviderContract(modelConfig, request, false);
    }

    private static void resolveVideoRegenerationSource(
            VideoProviderClient client, AiModelConfigVo config, MediaVideoGenerateRequest request) {
        if (client
                instanceof
                cn.tolim.righthand.application.core.media.provider.impl.MinimaxH3RegenerationProviderClient
                        regeneration) {
            regeneration.resolveSource(config, request);
        }
    }

    static void validateVideoProviderContract(
            AiModelConfigVo modelConfig, MediaVideoGenerateRequest request, boolean promptPending) {
        AgnesVideoProviderClient.validateLegacyReferenceInputs(modelConfig, request);
        if (modelConfig != null
                && MinimaxH3Constants.PROTOCOL_VIDEO.equalsIgnoreCase(StrUtil.trim(modelConfig.getProtocol()))) {
            MinimaxH3VideoRequestBuilder.buildSubmissionBodyForValidation(modelConfig, request, promptPending);
            return;
        }
        String internalAspectRatio = request == null ? null : request.getAspectRatio();
        boolean followInput = request != null && ModelCapabilityResolver.isVideoAspectRatioFollowInput(modelConfig);
        if (followInput) {
            request.setAspectRatio(ModelCapabilityResolver.resolveVideoProviderAspectRatio(modelConfig));
        }
        try {
            if (modelConfig != null
                    && KlingConstants.PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(modelConfig.getProviderCode()))) {
                KlingVideoRequestBuilder.validateFullRequest(modelConfig, request, promptPending);
                return;
            }
            if (modelConfig != null
                    && DmcH3VideoRequestBuilder.PROTOCOL.equalsIgnoreCase(StrUtil.trim(modelConfig.getProtocol()))) {
                DmcH3VideoRequestBuilder.build(modelConfig, request, promptPending);
                return;
            }
            if (modelConfig != null
                    && VolcengineConstants.PROTOCOL_SEEDANCE_VIDEO.equalsIgnoreCase(
                            StrUtil.trim(modelConfig.getProtocol()))) {
                VolcengineVideoProviderClient.validateFullRequest(modelConfig, request, promptPending);
                return;
            }
            if (modelConfig != null
                    && ConfigurableAsyncMediaConstants.PROTOCOL_VIDEO.equalsIgnoreCase(
                            StrUtil.trim(modelConfig.getProtocol()))) {
                ConfigurableAsyncVideoProviderClient.validateFullRequest(modelConfig, request);
                return;
            }
            if (Wan3VideoRequestBuilder.supportsModel(modelConfig)) {
                Wan3VideoRequestBuilder.validateFullRequest(modelConfig, request, promptPending);
                return;
            }
            if (AgnesVideo25RequestBuilder.supportsModel(modelConfig)) {
                AgnesVideo25RequestBuilder.validateFullRequest(modelConfig, request, promptPending);
            }
        } finally {
            if (followInput) {
                request.setAspectRatio(internalAspectRatio);
            }
        }
    }

    private static int countUrlList(Object raw) {
        if (!(raw instanceof java.util.List<?> list)) {
            return 0;
        }
        int count = 0;
        for (Object item : list) {
            if (item != null && StringUtils.isNotBlank(String.valueOf(item))) {
                count++;
            }
        }
        return count;
    }

    private void validateTextRequest(MediaTextGenerateRequest request) {
        if (request == null) {
            throw MediaPreparationErrorCode.MEDIA_INPUTS_INVALID.reject(
                    Messages.get("error.application_core.generation.service.impl.generic_generation_facade_impl.50"));
        }
        boolean hasPrompt = StringUtils.isNotBlank(request.getPrompt());
        boolean hasMessageBody = false;
        if (CollectionUtil.isNotEmpty(request.getMessages())) {
            for (MediaTextGenerateRequest.TextMessageItem item : request.getMessages()) {
                if (item != null
                        && (StringUtils.isNotBlank(item.getContent())
                                || CollectionUtil.isNotEmpty(item.getParts())
                                || "tool".equalsIgnoreCase(item.getRole())
                                        && item.getToolCallId() != null
                                        && item.getContent() != null)) {
                    hasMessageBody = true;
                    break;
                }
            }
        }
        if (!hasPrompt && !hasMessageBody) {
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_EMPTY,
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.7"));
        }
    }

    private String summarizeTextPromptForTask(MediaTextGenerateRequest request) {
        if (StringUtils.isNotBlank(request.getTaskPromptDigest())) {
            return limitTaskPromptSummary(request.getTaskPromptDigest());
        }
        if (StringUtils.isNotBlank(request.getPrompt())) {
            return limitTaskPromptSummary(request.getPrompt());
        }
        StringBuilder sb = new StringBuilder();
        boolean hasNonSystemContent = false;
        if (CollectionUtil.isNotEmpty(request.getMessages())) {
            for (MediaTextGenerateRequest.TextMessageItem item : request.getMessages()) {
                if (item == null) {
                    continue;
                }
                if ("system".equalsIgnoreCase(item.getRole())) {
                    continue;
                }
                if (StringUtils.isNotBlank(item.getContent())) {
                    sb.append(item.getContent()).append(';');
                    hasNonSystemContent = true;
                }
                if (CollectionUtil.isNotEmpty(item.getParts())) {
                    long mediaCount = item.getParts().stream()
                            .filter(Objects::nonNull)
                            .filter(part -> !"text".equalsIgnoreCase(part.getType()))
                            .count();
                    if (mediaCount > 0) {
                        sb.append("[媒体:").append(mediaCount).append("];");
                        hasNonSystemContent = true;
                    }
                }
            }
            if (!hasNonSystemContent) {
                MediaTextGenerateRequest.TextMessageItem first =
                        request.getMessages().get(0);
                String role = first == null ? "unknown" : StringUtils.defaultString(first.getRole(), "unknown");
                sb.append("[system-only:").append(role).append("]");
            }
        }
        return limitTaskPromptSummary(sb.toString());
    }

    private String summarizeImagePromptForTask(MediaImageGenerateRequest request) {
        if (StringUtils.isNotBlank(request.getTaskPromptDigest())) {
            return limitTaskPromptSummary(request.getTaskPromptDigest());
        }
        return limitTaskPromptSummary(request.getPrompt());
    }

    private String summarizeVideoPromptForTask(MediaVideoGenerateRequest request) {
        if (StringUtils.isNotBlank(request.getTaskPromptDigest())) {
            return limitTaskPromptSummary(request.getTaskPromptDigest());
        }
        return limitTaskPromptSummary(request.getPrompt());
    }

    private String limitTaskPromptSummary(String prompt) {
        if (prompt == null) {
            return null;
        }
        int codePoints = prompt.codePointCount(0, prompt.length());
        if (codePoints <= MEDIA_TASK_PROMPT_SUMMARY_CODE_POINTS) {
            return prompt;
        }
        return prompt.substring(0, prompt.offsetByCodePoints(0, MEDIA_TASK_PROMPT_SUMMARY_CODE_POINTS));
    }

    private AiModelConfigVo resolveTextModel(MediaTextGenerateRequest request) {
        if (!request.isStrictModelSelection()) {
            return resolveModel(request.getModelName(), MediaType.TEXT, request.getUserId());
        }
        AiModelConfigVo model = StringUtils.isBlank(request.getModelName())
                ? null
                : request.getUserId() == null
                        ? aiModelConfigService.selectByModelCode(request.getModelName())
                        : aiModelConfigService.selectByModelCodeForUser(request.getModelName(), request.getUserId());
        if (model == null || !"text".equalsIgnoreCase(model.getModelType())) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.75",
                    request.getModelName()));
            throw MediaPreparationErrorCode.MODEL_UNAVAILABLE.reject(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.79"));
        }
        return model;
    }

    private AiModelConfigVo resolveModel(String requestedModel, MediaType mediaType, Long userId) {
        if (userId == null) return resolveModel(requestedModel, mediaType);
        String modelCode = StringUtils.isNotBlank(requestedModel)
                ? requestedModel
                : resolveModel(requestedModel, mediaType).getModelCode();
        AiModelConfigVo selected = aiModelConfigService.selectByModelCodeForUser(modelCode, userId);
        if (selected == null)
            throw MediaPreparationErrorCode.MODEL_UNAVAILABLE.reject(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.79"));
        return requireModelType(selected, mediaType);
    }

    private AiModelConfigVo resolveModel(String requestedModel, MediaType mediaType) {
        AiModelConfigVo byName = null;
        if (StringUtils.isNotBlank(requestedModel)) {
            byName = aiModelConfigService.selectByModelCode(requestedModel);
            if (byName == null) {
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.76",
                        requestedModel,
                        mediaType));
                throw MediaPreparationErrorCode.MODEL_UNAVAILABLE.reject(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.79"));
            }
        }
        if (byName != null) {
            return requireModelType(byName, mediaType);
        }
        String defaultModel;
        if (mediaType == MediaType.IMAGE) {
            defaultModel = DEFAULT_IMAGE_MODEL;
        } else if (mediaType == MediaType.VIDEO) {
            defaultModel = DEFAULT_VIDEO_MODEL;
        } else if (mediaType == MediaType.AUDIO) {
            throw MediaPreparationErrorCode.MODEL_REQUIRED.reject(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.80"));
        } else {
            defaultModel = DEFAULT_TEXT_MODEL;
        }
        byName = aiModelConfigService.selectByModelCode(defaultModel);
        if (byName != null) {
            return requireModelType(byName, mediaType);
        }
        String category;
        if (mediaType == MediaType.IMAGE) {
            category = "image";
        } else if (mediaType == MediaType.VIDEO) {
            category = "video";
        } else if (mediaType == MediaType.AUDIO) {
            category = "audio";
        } else {
            category = "text";
        }
        AiModelConfigVo byCategory = aiModelConfigService.selectByCategoryWithHighestPriority(category);
        if (byCategory != null) {
            return requireModelType(byCategory, mediaType);
        }
        throw MediaPreparationErrorCode.MODEL_UNAVAILABLE.reject(Messages.get(
                "error.application_core.media.service.impl.media_generation_service_impl.81", mediaType.name()));
    }

    private AiModelConfigVo resolveModel(
            String requestedModel, MediaType mediaType, String businessFuncCode, String capabilityCode, Long userId) {
        if (StringUtils.isNotBlank(requestedModel) && StringUtils.isNotBlank(capabilityCode)) {
            var selected = userId == null
                    ? aiModelConfigService.selectByModelCode(requestedModel, capabilityCode)
                    : aiModelConfigService.selectByModelCodeForUser(requestedModel, userId, capabilityCode);
            if (selected == null)
                throw MediaPreparationErrorCode.MODEL_UNAVAILABLE.reject(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.79"));
            return requireModelType(selected, mediaType);
        }
        if (StringUtils.isNotBlank(requestedModel) || StringUtils.isBlank(businessFuncCode)) {
            return resolveModel(requestedModel, mediaType, userId);
        }
        java.util.LinkedHashSet<Long> orderedModelIds = modelBusinessBindings.forFunction(businessFuncCode).stream()
                .filter(binding -> StringUtils.isBlank(capabilityCode)
                        ? Boolean.TRUE.equals(binding.getDefaultCapability())
                        : Objects.equals(capabilityCode, binding.getCapabilityCode()))
                .map(cn.tolim.righthand.application.core.platform.domain.RightHandAiBusinessModelBinding::getModelId)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
        for (Long modelId : orderedModelIds) {
            AiModelConfigVo candidate = aiModelConfigService.selectByModelId(modelId);
            if (candidate == null || !mediaType.name().equalsIgnoreCase(candidate.getModelType())) continue;
            return userId == null ? candidate : resolveModel(candidate.getModelCode(), mediaType, userId);
        }
        log.info(Messages.get(
                "log.application_core.media.service.impl.media_generation_service_impl.77",
                businessFuncCode,
                capabilityCode));
        throw MediaPreparationErrorCode.MODEL_UNAVAILABLE.reject(
                Messages.get("error.application_core.media.service.impl.media_generation_service_impl.82"));
    }

    private void captureProviderRoute(RightHandMediaTask task, AiModelConfigVo config) {
        task.setProviderRouteSnapshotJson(
                config.getDedicatedConnectionRevision() == null
                                && "tokendance".equalsIgnoreCase(config.getProviderCode())
                        ? cn.tolim.righthand.application.core.tokendance.credential.TokenDanceTaskRouteSnapshot.capture(
                                config)
                        : cn.tolim.righthand.application.core.model.definition.ModelTaskRouteSnapshot.capture(config));
        if (config.getCapabilityCode() != null || "tokendance".equalsIgnoreCase(config.getProviderCode())) {
            task.setProtocol(config.getProtocol());
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelTaskConfigurationResolver
            taskConfigurationResolver;

    AiModelConfigVo resolveTaskModelConfig(RightHandMediaTask task) {
        return taskConfigurationResolver.resolve(task);
    }

    private AiModelConfigVo requireModelType(AiModelConfigVo modelConfig, MediaType mediaType) {
        String expectedType = mediaType.name();
        if (StringUtils.isBlank(modelConfig.getModelType())
                || !expectedType.equalsIgnoreCase(modelConfig.getModelType())) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.78",
                    modelConfig.getModelCode(),
                    expectedType,
                    modelConfig.getModelType()));
            throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.23"));
        }
        return modelConfig;
    }

    private static final long IDEMPOTENT_WINDOW_MILLIS = 60L * 60L * 1000L;

    private RightHandMediaTask findRecentTaskByHash(String requestHash) {
        Date windowStart = new Date(System.currentTimeMillis() - IDEMPOTENT_WINDOW_MILLIS);
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<RightHandMediaTask>()
                .eq(RightHandMediaTask::getRequestHash, requestHash)
                .ne(RightHandMediaTask::getStatus, MediaTaskStatus.FAILED.name())
                .ge(RightHandMediaTask::getCreateTime, windowStart)
                .orderByDesc(RightHandMediaTask::getCreateTime);
        return rightHandMediaTaskMapper.selectOne(wrapper);
    }

    private RightHandMediaTask findTaskByIdempotencyKey(String idempotencyKey) {
        if (StrUtil.isBlank(idempotencyKey)) {
            return null;
        }
        return rightHandMediaTaskMapper.selectOne(
                new LambdaQueryWrapper<RightHandMediaTask>().eq(RightHandMediaTask::getIdempotencyKey, idempotencyKey));
    }

    private void validateTextIdempotencyWinner(
            RightHandMediaTask winner, MediaTextGenerateRequest request, Long effectiveUserId, String modelCode) {
        String storedAttemptId = null;
        if (StrUtil.isNotBlank(winner.getRequestJson())) {
            try {
                storedAttemptId = JSONUtil.parseObj(winner.getRequestJson()).getStr("billingAttemptId");
            } catch (Exception parseEx) {
                log.error(
                        Messages.get(
                                "log.application_core.media.service.impl.media_generation_service_impl.79",
                                winner.getId()),
                        parseEx);
            }
        }
        boolean sameIdentity = Objects.equals(effectiveUserId, winner.getUserId())
                && Objects.equals(request.getBizTaskId(), winner.getBizTaskId())
                && Objects.equals(
                        StrUtil.blankToDefault(request.getBizTaskType(), null),
                        StrUtil.blankToDefault(winner.getBizTaskType(), null))
                && Objects.equals(modelCode, winner.getModelName())
                && Objects.equals(request.getBillingAttemptId(), storedAttemptId)
                && Objects.equals(
                        buildRequestHash(MediaType.TEXT.name(), request, effectiveUserId), winner.getRequestHash());
        if (!sameIdentity) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.80",
                    request.getCallId(),
                    winner.getId(),
                    effectiveUserId,
                    winner.getUserId(),
                    request.getBizTaskType(),
                    request.getBizTaskId(),
                    winner.getBizTaskType(),
                    winner.getBizTaskId(),
                    modelCode,
                    winner.getModelName(),
                    request.getBillingAttemptId(),
                    storedAttemptId));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.34"));
        }
    }

    private void validateMediaIdempotencyWinner(
            RightHandMediaTask winner,
            String callId,
            String requestHash,
            Long effectiveUserId,
            Long bizTaskId,
            String bizTaskType,
            MediaType mediaType,
            String modelCode) {
        if (StrUtil.isBlank(callId)) {
            return;
        }
        boolean sameIdentity = Objects.equals(effectiveUserId, winner.getUserId())
                && Objects.equals(bizTaskId, winner.getBizTaskId())
                && Objects.equals(
                        StrUtil.blankToDefault(bizTaskType, null),
                        StrUtil.blankToDefault(winner.getBizTaskType(), null))
                && Objects.equals(mediaType.name(), winner.getMediaType())
                && Objects.equals(modelCode, winner.getModelName())
                && Objects.equals(requestHash, winner.getRequestHash());
        if (!sameIdentity) {
            log.error(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.81",
                    callId,
                    winner.getId(),
                    mediaType,
                    bizTaskType,
                    bizTaskId,
                    winner.getBizTaskType(),
                    winner.getBizTaskId(),
                    requestHash,
                    winner.getRequestHash()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.35"));
        }
    }

    private void repairExistingIfOssMissing(RightHandMediaTask existing) {
        if (!MediaTaskStatus.SUCCEEDED.name().equals(existing.getStatus())) {
            return;
        }
        if (StringUtils.isNotBlank(existing.getOssUrl()) || StringUtils.isBlank(existing.getOriginUrl())) {
            return;
        }
        try {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.82", existing.getId()));
            persistOssIfNeeded(existing);
            if (StringUtils.isNotBlank(existing.getOssUrl())) {
                updateTaskWithPayloadArchive(existing);
                tryInvokeGenResultCallback(existing);
                publishOssPersistedEventSafely(existing);
            }
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.83",
                            existing.getId(),
                            ex.getMessage()),
                    ex);
        }
    }

    private String buildRequestHash(String mediaType, Object request, Long userId) {
        String stableBody = serializeStable(request);
        String payload = mediaType + "|" + userId + "|" + stableBody;
        return SecureUtil.sha256(payload);
    }

    private String serializeStable(Object obj) {
        if (obj == null) {
            return "null";
        }
        if (obj instanceof CharSequence || obj instanceof Number || obj instanceof Boolean) {
            return String.valueOf(obj);
        }
        if (obj instanceof java.util.Map<?, ?> map) {
            java.util.TreeMap<String, Object> sorted = new java.util.TreeMap<>();
            for (java.util.Map.Entry<?, ?> e : map.entrySet()) {
                sorted.put(String.valueOf(e.getKey()), e.getValue());
            }
            StringBuilder sb = new StringBuilder("{");
            sorted.forEach((k, v) ->
                    sb.append(k).append("=").append(serializeStable(v)).append(";"));
            return sb.append("}").toString();
        }
        if (obj instanceof java.util.Collection<?> coll) {
            StringBuilder sb = new StringBuilder("[");
            for (Object e : coll) {
                sb.append(serializeStable(e)).append(",");
            }
            return sb.append("]").toString();
        }
        if (obj.getClass().isArray()) {
            StringBuilder sb = new StringBuilder("[");
            int len = java.lang.reflect.Array.getLength(obj);
            for (int i = 0; i < len; i++) {
                sb.append(serializeStable(java.lang.reflect.Array.get(obj, i))).append(",");
            }
            return sb.append("]").toString();
        }
        java.util.TreeMap<String, Object> fieldValues = new java.util.TreeMap<>();
        Class<?> clazz = obj.getClass();
        while (clazz != null && clazz != Object.class) {
            for (java.lang.reflect.Field f : clazz.getDeclaredFields()) {
                int mod = f.getModifiers();
                if (java.lang.reflect.Modifier.isStatic(mod) || java.lang.reflect.Modifier.isTransient(mod)) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    fieldValues.put(f.getName(), f.get(obj));
                } catch (IllegalAccessException ignore) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        StringBuilder sb = new StringBuilder(obj.getClass().getSimpleName()).append("{");
        fieldValues.forEach(
                (k, v) -> sb.append(k).append("=").append(serializeStable(v)).append(";"));
        return sb.append("}").toString();
    }

    private Long getCurrentUserIdSafe() {
        if (!LoginHelper.isLogin()) {
            return null;
        }
        return LoginHelper.getUserId();
    }

    private void fillCreateInfo(RightHandMediaTask task) {
        String userStr = task.getUserId() != null ? String.valueOf(task.getUserId()) : "";
        Date now = new Date();
        task.setCreateBy(userStr);
        task.setCreateTime(now);
        task.setUpdateBy(userStr);
        task.setUpdateTime(now);
    }

    private MediaTaskArchiveService.PreparedTerminalPayload fillUpdateInfo(RightHandMediaTask task) {
        if (MediaTaskStatus.FAILED.name().equals(task.getStatus())) {
            if (TaskErrorSnapshot.read(task.getErrorDetailJson()) == null) {
                task.setErrorDetailJson(TaskErrorSnapshot.write(ErrorNormalizer.normalize(
                        String.valueOf(task.getId()), null, task.getModelName(), -1, task.getErrorMessage())));
            }
        } else {
            task.setErrorDetailJson(null);
        }
        if (MediaType.TEXT.name().equals(task.getMediaType())) {
            task.setResponseJson(ReasoningContentSanitizer.sanitizeJson(task.getResponseJson()));
            if (StringUtils.isNotBlank(task.getErrorMessage())) {
                task.setErrorMessage(ProviderErrorSanitizer.safeMessage(
                        task.getErrorMessage(),
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.83")));
            }
        }
        if ((MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                        || MediaTaskStatus.FAILED.name().equals(task.getStatus()))
                && task.getTerminalTime() == null) {
            task.setTerminalTime(new Date());
        }
        MediaTaskArchiveService.PreparedTerminalPayload preparedPayload =
                mediaTaskArchiveService.prepareTerminalPayload(task, task.getStatus(), task.getResponseJson());
        task.setRequestJson(preparedPayload.getRequestJson());
        task.setResponseJson(preparedPayload.getResponseJson());
        task.setResultText(MediaTaskPayloadSanitizer.sanitizeForStorage(task.getResultText()));
        task.setErrorMessage(MediaTaskPayloadSanitizer.sanitizeForStorage(task.getErrorMessage()));
        String userStr = task.getUserId() != null ? String.valueOf(task.getUserId()) : "";
        task.setUpdateBy(userStr);
        task.setUpdateTime(new Date());
        return preparedPayload;
    }

    private int updateTaskWithPayloadArchive(RightHandMediaTask task) {
        return updateTaskWithPayloadArchive(task, true);
    }

    private int updateTaskWithPayloadArchive(RightHandMediaTask task, boolean archiveAllowed) {
        MediaTaskArchiveService.PreparedTerminalPayload preparedPayload = fillUpdateInfo(task);
        int rows = rightHandMediaTaskMapper.updateById(task);
        if (rows > 0 && archiveAllowed) {
            mediaTaskArchiveService.archiveAfterCommit(preparedPayload);
        }
        return rows;
    }

    private void safeNotifyTextSink(Long taskId, String event, Runnable notification) {
        try {
            notification.run();
        } catch (RuntimeException observerError) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.84",
                    taskId,
                    event,
                    observerError.getClass().getSimpleName()));
        }
    }

    private record PreparedBatchUnit(RightHandMediaTask task, AiModelConfigVo modelConfig, BillingInput billingInput) {}

    private PreparedBatchUnit buildPreparedBatchUnit(
            MediaBatchGenerateRequest.BatchGenerateItem item,
            String batchId,
            Long userId,
            int ordinal,
            MediaBatchGenerateRequest batchRequest) {
        String mediaTypeNorm = normalizeBatchMediaType(item.getMediaType());
        if (mediaTypeNorm == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.36"));
        }
        if (Objects.equals(MediaType.IMAGE.name(), mediaTypeNorm)) {
            MediaImageGenerateRequest imgReq = item.getImageRequest();
            if (imgReq == null) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.37"));
            }
            AiModelConfigVo modelConfig = invocationResolver.select(
                    resolveModel(imgReq.getModelName(), MediaType.IMAGE, userId), imgReq.getCapabilityCode());
            validateAndNormalizeProtectedImageEdit(imgReq, modelConfig, true);
            normalizeWholeImageEditSize(imgReq, modelConfig, true);
            invocationResolver.normalize(modelConfig, imgReq);
            validatePromptForModel(modelConfig, imgReq.getPrompt());
            ModelCapabilityValidator.validatePrompt(modelConfig, imgReq.getPrompt());
            ImageProviderClient imageClient = resolveImageClient(imgReq.getModelName(), modelConfig);
            ModelInputCapabilityValidator.validateRawImageInputs(modelConfig, imgReq);
            ReferenceMediaRequestNormalizer.normalize(
                    modelConfig, imgReq, imageClient.fallbackMaxReferenceImages(modelConfig));
            ModelInputCapabilityValidator.normalizeAndValidateImage(modelConfig, imgReq);
            verifiedMediaInputService.image(modelConfig, imgReq);
            validateMinReferenceImages(modelConfig, countImageRequestReferenceImages(imgReq));
            ModelCapabilityValidator.normalizeImageAspectRatio(modelConfig, imgReq);
            ModelCapabilityValidator.validateImage(modelConfig, imgReq);
            ImageProviderClient client = resolveImageClient(imgReq.getModelName(), modelConfig);
            client.validateRequest(modelConfig, imgReq);
            RightHandMediaTask task = new RightHandMediaTask();
            task.setUserId(userId);
            task.setProjectId(imgReq.getProjectId() != null ? imgReq.getProjectId() : batchRequest.getProjectId());
            task.setEpisodeId(imgReq.getEpisodeId() != null ? imgReq.getEpisodeId() : batchRequest.getEpisodeId());
            task.setMediaType(MediaType.IMAGE.name());
            task.setProtocol(client.protocol());
            task.setModelName(modelConfig.getModelCode());
            captureProviderRoute(task, modelConfig);
            task.setPrompt(summarizeImagePromptForTask(imgReq));
            task.setRequestHash(
                    buildRequestHash(MediaType.IMAGE.name() + "|" + batchId + "|" + ordinal, imgReq, userId));
            task.setRequestJson(MediaTaskPayloadSanitizer.serializeRequest(imgReq));
            task.setStatus(MediaTaskStatus.QUEUED.name());
            task.setBillingStatus(MediaBillingStatus.INIT.name());
            task.setRetryCount(0);
            task.setCallbackRecordId(imgReq.getRecordId());
            task.setCallbackCategory(imgReq.getCategory());
            task.setBatchId(batchId);
            fillCreateInfo(task);
            return new PreparedBatchUnit(
                    task,
                    modelConfig,
                    BillingInputExtractor.fromImageRequest(
                            imgReq,
                            task.getModelName(),
                            modelConfig == null ? null : modelConfig.getMaxOutputCount(),
                            modelConfig));
        }
        if (Objects.equals(MediaType.VIDEO.name(), mediaTypeNorm)) {
            MediaVideoGenerateRequest vidReq = item.getVideoRequest();
            if (vidReq == null) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.38"));
            }
            if (CollectionUtil.isNotEmpty(vidReq.sourceVideoIds())) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.39"));
            }
            AiModelConfigVo modelConfig = invocationResolver.select(
                    resolveModel(vidReq.getModelName(), MediaType.VIDEO, userId), vidReq.getCapabilityCode());
            invocationResolver.normalize(modelConfig, vidReq);
            validatePromptForModel(modelConfig, vidReq.getPrompt());
            ModelCapabilityValidator.validatePrompt(modelConfig, vidReq.getPrompt());
            validateVideoProviderContract(modelConfig, vidReq);
            ModelInputCapabilityValidator.validateRawVideoInputs(modelConfig, vidReq);
            Wan3VideoRequestBuilder.validateRawInputs(modelConfig, vidReq);
            AgnesVideo25RequestBuilder.validateRawInputs(modelConfig, vidReq);
            VideoProviderClient videoClient = resolveVideoClient(vidReq.getModelName(), modelConfig);
            if (videoClient
                    instanceof
                    cn.tolim.righthand.application.core.media.provider.impl.MinimaxH3RegenerationProviderClient) {
                vidReq.setUserId(userId);
                if (vidReq.getProjectId() == null) vidReq.setProjectId(batchRequest.getProjectId());
                resolveVideoRegenerationSource(videoClient, modelConfig, vidReq);
            }
            ReferenceMediaRequestNormalizer.normalize(
                    modelConfig,
                    vidReq,
                    videoClient.fallbackMaxReferenceImages(modelConfig),
                    videoClient.fallbackMaxReferenceVideos(modelConfig));
            validateVideoRequestReferenceInputs(modelConfig, vidReq);
            if (ModelCapabilityResolver.isVideoAspectRatioFollowInput(modelConfig)
                    && StrUtil.isBlank(vidReq.getAspectRatio())) {
                vidReq.setAspectRatio(ModelCapabilityResolver.resolveVideoAspectRatio(modelConfig, null));
            }
            ModelCapabilityValidator.normalizeVideoAspectRatio(modelConfig, vidReq);
            if (!isLipSyncRequest(modelConfig, vidReq)) {
                ModelCapabilityValidator.validateVideo(
                        modelConfig, vidReq.getDurationSeconds(), vidReq.getAspectRatio(), vidReq.getOptions());
            }
            ModelCapabilityValidator.normalizeAndValidateVideoAudio(modelConfig, vidReq);
            ModelInputCapabilityValidator.validateVideoQuote(modelConfig, vidReq, false);
            verifiedMediaInputService.video(modelConfig, vidReq);
            invocationResolver.validateVerifiedMaterials(modelConfig, vidReq);
            ModelCapabilityValidator.normalizeAndValidateReferenceAudios(modelConfig, vidReq);
            ModelInputCapabilityValidator.validateVideo(modelConfig, vidReq);
            validateVideoProviderContract(modelConfig, vidReq);
            VideoProviderClient client = resolveVideoClient(vidReq.getModelName(), modelConfig);
            client.validateRequest(modelConfig, vidReq);
            RightHandMediaTask task = new RightHandMediaTask();
            task.setUserId(userId);
            task.setProjectId(vidReq.getProjectId() != null ? vidReq.getProjectId() : batchRequest.getProjectId());
            task.setEpisodeId(vidReq.getEpisodeId() != null ? vidReq.getEpisodeId() : batchRequest.getEpisodeId());
            task.setMediaType(MediaType.VIDEO.name());
            task.setProtocol(client.protocol());
            task.setModelName(modelConfig.getModelCode());
            captureProviderRoute(task, modelConfig);
            task.setPrompt(summarizeVideoPromptForTask(vidReq));
            task.setRequestHash(
                    buildRequestHash(MediaType.VIDEO.name() + "|" + batchId + "|" + ordinal, vidReq, userId));
            task.setRequestJson(MediaTaskPayloadSanitizer.serializeRequest(vidReq));
            task.setStatus(MediaTaskStatus.QUEUED.name());
            task.setBillingStatus(MediaBillingStatus.INIT.name());
            task.setRetryCount(0);
            task.setCallbackRecordId(vidReq.getRecordId());
            task.setCallbackCategory(vidReq.getCategory());
            task.setBatchId(batchId);
            fillCreateInfo(task);
            return new PreparedBatchUnit(
                    task, modelConfig, BillingInputExtractor.fromVideoRequest(vidReq, modelConfig));
        }
        throw new ServiceException(
                Messages.get("error.application_core.media.service.impl.media_generation_service_impl.36"));
    }

    private static String normalizeBatchMediaType(String raw) {
        if (StringUtils.isBlank(raw)) {
            return null;
        }
        String u = raw.trim().toUpperCase(Locale.ROOT);
        if (Objects.equals(MediaType.IMAGE.name(), u) || Objects.equals(MediaType.VIDEO.name(), u)) {
            return u;
        }
        return null;
    }

    @Override
    public void submitComposeTaskAsync(Long taskId) {
        if (Objects.isNull(taskId)) {
            return;
        }
        try {
            threadPoolTaskExecutor.execute(() -> submitSingleTaskAsync(taskId));
        } catch (Exception rejectEx) {
            log.warn(
                    Messages.get("log.application_core.media.service.impl.media_generation_service_impl.85", taskId),
                    rejectEx);
        }
    }

    private void doSubmitComposeToProvider(RightHandMediaTask task) {
        long submitStartMs = System.currentTimeMillis();
        boolean runtimeCompose = BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType());
        try {
            VideoProviderClient client = getVideoClient(task.getProtocol());
            if (Objects.isNull(client)) {
                log.error(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.86",
                        task.getId(),
                        task.getProtocol()));
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.40"));
            }
            MediaVideoGenerateRequest req = buildComposeSubmitRequest(task);
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.87",
                    task.getId(),
                    task.getProtocol()));
            ProviderSubmitResult submitResult = client.submit(null, req);
            if (runtimeCompose) {
                if (submitResult != null
                        && submitResult.getAudioDurationMs() != null
                        && submitResult.getAudioDurationMs() > 0) {
                    Map<String, Object> usage = new LinkedHashMap<>();
                    if (submitResult.getUsage() != null) usage.putAll(submitResult.getUsage());
                    usage.put("actualDuration", (submitResult.getAudioDurationMs() + 999L) / 1000L);
                    submitResult.setUsage(usage);
                }
                MediaSubmissionEvidenceVerdict receipt =
                        mediaSubmissionReconciliationService.recordProviderReceipt(task, submitResult);
                if (receipt == MediaSubmissionEvidenceVerdict.UNKNOWN) {
                    finishInterruptedSubmission(
                            task,
                            new ProviderSubmissionOutcomeUnknownException(
                                    submitResult == null ? null : submitResult.getSubmissionErrorMessage()));
                    return;
                }
            }
            if (runtimeCompose && confirmedSubmissionFailure(submitResult)) {
                taskCompletionService.completeTask(task.getId(), confirmedFailureTerminal(submitResult));
                return;
            }
            if (submitResult != null && StringUtils.isNotBlank(submitResult.getDirectUrl())) {
                long duration = submitResult.getAudioDurationMs() == null
                        ? 0L
                        : (submitResult.getAudioDurationMs() + 999L) / 1000L;
                ProviderTaskResult terminal = ProviderTaskResult.builder()
                        .status(MediaTaskStatus.SUCCEEDED.name())
                        .resultUrl(submitResult.getDirectUrl())
                        .outputDurationSeconds(duration)
                        .rawResponse(submitResult.getRawResponse())
                        .providerStatus("Success")
                        .querySuccessful(Boolean.TRUE)
                        .terminalConfirmed(Boolean.TRUE)
                        .build();
                boolean completed = taskCompletionService.completeTask(task.getId(), terminal);
                log.info(
                        "compose local completed, taskId={}, elapsedMs={}",
                        task.getId(),
                        System.currentTimeMillis() - submitStartMs);
                if (!completed) {
                    log.warn("compose local terminal CAS not won, taskId={}", task.getId());
                }
                return;
            }
            String providerTaskId = submitResult == null ? null : submitResult.getProviderTaskId();
            if (StringUtils.isBlank(providerTaskId)) {
                String err = submitResult == null ? "提交失败" : extractErrorMessage(submitResult.getRawResponse());
                log.error(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.88", task.getId(), err));
                failCompose(task, err);
                return;
            }
            task.setProviderTaskId(providerTaskId);
            task.setResponseJson(submitResult.getRawResponse());
            taskDispatchService.initComposeDispatchSchedule(task);
            requiresNewTxTemplate.executeWithoutResult(s -> updateTaskWithPayloadArchive(task));
            log.info(
                    "compose submit accepted, taskId={}, providerTaskId={}, elapsedMs={}",
                    task.getId(),
                    providerTaskId,
                    System.currentTimeMillis() - submitStartMs);
        } catch (cn.tolim.righthand.application.core.compose.exception.ComposeUpstreamUnavailableException ex) {
            if (runtimeCompose) {
                finishInterruptedSubmission(task, ex);
                return;
            }
            if (MpsVideoProviderClient.PROTOCOL_MPS.equalsIgnoreCase(task.getProtocol())
                    || cn.tolim.righthand.application.core.compose.config.MpsConfigManager.MODE_ALIYUN_IMS.equals(
                            task.getProtocol())) {
                log.warn(
                        "compose cloud submit result unknown, keep pending for callback, taskId={}, protocol={}, error={}",
                        task.getId(),
                        task.getProtocol(),
                        ex.getMessage());
            } else {
                boolean requeued = taskCompletionService.requeueUnsubmittedTask(task.getId());
                log.warn(
                        "compose submit result unknown, requeue taskId={}, requeued={}, error={}",
                        task.getId(),
                        requeued,
                        ex.getMessage());
            }
        } catch (Exception ex) {
            if (runtimeCompose) {
                finishInterruptedSubmission(task, ex);
                return;
            }
            log.error("compose submit failed, taskId={}", task.getId(), ex);
            failCompose(
                    task,
                    StringUtils.defaultIfBlank(
                            ex.getMessage(),
                            Messages.get(
                                    "error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")));
        }
    }

    private void failCompose(RightHandMediaTask task, String errorDetail) {
        task.setStatus(MediaTaskStatus.FAILED.name());
        task.setErrorMessage(Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.1"));
        try {
            requiresNewTxTemplate.executeWithoutResult(s -> {
                updateTaskWithPayloadArchive(task);
                ProviderTaskResult failResult = ProviderTaskResult.builder()
                        .status(MediaTaskStatus.FAILED.name())
                        .errorMessage(errorDetail)
                        .build();
                composeCompletionService.onFailed(task, failResult);
            });
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.89", task.getId()),
                    ex);
        }
        releaseConcurrencyAfterCompletion(task);
    }

    private MediaVideoGenerateRequest buildComposeSubmitRequest(RightHandMediaTask task) {
        MediaVideoGenerateRequest req = new MediaVideoGenerateRequest();
        req.setModelName(task.getModelName());
        req.setUserId(task.getUserId());
        Map<String, Object> options = new java.util.LinkedHashMap<>();
        cn.hutool.json.JSONObject archived = JSONUtil.parseObj(task.getRequestJson());
        if (cn.tolim.righthand.application.core.compose.config.MpsConfigManager.MODE_TENCENT_MPS.equals(
                task.getProtocol())) {
            Object editMediaBody =
                    archived.containsKey("editMediaRequest") ? archived.get("editMediaRequest") : archived;
            options.put(
                    cn.tolim.righthand.application.core.media.provider.impl.MpsVideoProviderClient
                            .OPTION_EDIT_MEDIA_REQUEST,
                    editMediaBody);
        }
        if (archived.containsKey("composePlan")) {
            options.put(
                    cn.tolim.righthand.application.core.media.provider.impl.AliyunImsVideoProviderClient
                            .OPTION_COMPOSE_PLAN,
                    archived.get("composePlan"));
        }
        req.setOptions(options);
        return req;
    }

    private void dispatchDeferredTask(Long taskId) {
        Thread caller = Thread.currentThread();
        AtomicBoolean callerFallback = new AtomicBoolean();
        try {
            threadPoolTaskExecutor.execute(new FutureTask<Void>(() -> {
                if (Thread.currentThread() != caller) {
                    submitSingleTaskAsync(taskId);
                } else {
                    callerFallback.set(true);
                }
                return null;
            }));
            if (callerFallback.get()) {
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.90", taskId));
            }
        } catch (RuntimeException rejected) {
            log.warn(
                    Messages.get("log.application_core.media.service.impl.media_generation_service_impl.91", taskId),
                    rejected);
        }
    }

    private void submitSingleTaskAsync(Long taskId) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null) {
            log.warn("batch submit skipped, task not found, taskId={}", taskId);
            return;
        }
        if (!MediaTaskStatus.QUEUED.name().equals(task.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.92",
                    taskId,
                    task.getStatus()));
            return;
        }
        String executionPermit = concurrencyLimiter.reserve(task);
        boolean canRun = executionPermit != null;
        if (!canRun) {
            return;
        }
        String userStr = task.getUserId() != null ? String.valueOf(task.getUserId()) : "";
        LambdaUpdateWrapper<RightHandMediaTask> casWrapper = new LambdaUpdateWrapper<>();
        casWrapper.eq(RightHandMediaTask::getId, taskId);
        casWrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name());
        casWrapper.set(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name());
        casWrapper.set(RightHandMediaTask::getExecutionPermitToken, executionPermit);
        casWrapper.set(RightHandMediaTask::getUpdateBy, userStr);
        casWrapper.set(RightHandMediaTask::getUpdateTime, new Date());
        int rows = rightHandMediaTaskMapper.update(null, casWrapper);
        if (rows == 0) {
            log.info(Messages.get("log.application_core.media.service.impl.media_generation_service_impl.93", taskId));
            concurrencyLimiter.abortReservation(executionPermit);
            drainQueue();
            return;
        }
        task.setExecutionPermitToken(executionPermit);
        task.setStatus(MediaTaskStatus.PENDING.name());
        doSubmitToProvider(task);
    }

    private String extractErrorMessage(String rawResponse) {
        if (StringUtils.isBlank(rawResponse)) {
            return "上游响应为空";
        }
        try {
            JSONObject json = JSONObject.parseObject(rawResponse);
            String msg = null;
            String code = null;
            String status = null;
            String reason = null;
            JSONObject errorObj = json.getJSONObject("error");
            if (errorObj != null) {
                msg = errorObj.getString("message");
                code = errorObj.getString("code");
                if (StringUtils.isBlank(code)) {
                    code = errorObj.getString("type");
                }
                status = errorObj.getString("status");
                com.alibaba.fastjson2.JSONArray detailsArr = errorObj.getJSONArray("details");
                if (detailsArr != null && !detailsArr.isEmpty()) {
                    for (int i = 0; i < detailsArr.size(); i++) {
                        JSONObject detail = detailsArr.getJSONObject(i);
                        if (detail == null) {
                            continue;
                        }
                        String r = detail.getString("reason");
                        if (StringUtils.isNotBlank(r)) {
                            reason = r;
                            break;
                        }
                    }
                }
            }
            if (StringUtils.isBlank(msg)) {
                msg = json.getString("message");
            }
            if (StringUtils.isBlank(code)) {
                code = json.getString("code");
            }
            if (StringUtils.isBlank(msg)) {
                String fallback = json.getString("status_msg");
                if (StringUtils.isBlank(fallback)) {
                    fallback = json.getString("msg");
                }
                if (StringUtils.isBlank(fallback)) {
                    fallback = json.getString("error_msg");
                }
                msg = fallback;
            }
            if (StringUtils.isNotBlank(msg)
                    || StringUtils.isNotBlank(code)
                    || StringUtils.isNotBlank(status)
                    || StringUtils.isNotBlank(reason)) {
                StringBuilder sb = new StringBuilder();
                if (StringUtils.isNotBlank(code)) {
                    sb.append("code=").append(code);
                }
                if (StringUtils.isNotBlank(status)) {
                    if (sb.length() > 0) {
                        sb.append(", ");
                    }
                    sb.append("status=").append(status);
                }
                if (StringUtils.isNotBlank(reason)) {
                    if (sb.length() > 0) {
                        sb.append(", ");
                    }
                    sb.append("reason=").append(reason);
                }
                if (StringUtils.isNotBlank(msg)) {
                    if (sb.length() > 0) {
                        sb.append(", ");
                    }
                    sb.append("message=").append(msg);
                }
                return sb.toString();
            }
            return rawResponse.length() > 200 ? rawResponse.substring(0, 200) : rawResponse;
        } catch (Exception e) {
            return rawResponse.length() > 200 ? rawResponse.substring(0, 200) : rawResponse;
        }
    }

    private void closeTextExecutionSafely(RightHandMediaTask task) {
        closeSynchronousExecutionSafely(task);
    }

    private void closeSynchronousExecutionSafely(RightHandMediaTask task) {
        try {
            concurrencyLimiter.closeSynchronousExecution(task);
            drainQueue();
        } catch (RuntimeException failure) {
            log.error(
                    "Synchronous execution permit release deferred to lease recovery, taskId={}, errorType={}",
                    task.getId(),
                    failure.getClass().getSimpleName());
        }
    }

    private void releaseConcurrency(RightHandMediaTask task) {
        Long userId = task.getUserId();
        String modelName = task.getModelName();
        String executionPermit = task.getExecutionPermitToken();
        Runnable action = () -> {
            try {
                concurrencyLimiter.releaseToken(executionPermit);
            } catch (Exception e) {
                log.warn(
                        Messages.get(
                                "log.application_core.media.service.impl.media_generation_service_impl.94",
                                userId,
                                modelName),
                        e);
            }
            drainQueue();
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private void releaseConcurrencyAfterCompletion(RightHandMediaTask task) {
        Long userId = task.getUserId();
        String modelName = task.getModelName();
        String executionPermit = task.getExecutionPermitToken();
        Runnable action = () -> {
            try {
                concurrencyLimiter.releaseToken(executionPermit);
            } catch (Exception e) {
                log.warn(
                        Messages.get(
                                "log.application_core.media.service.impl.media_generation_service_impl.94",
                                userId,
                                modelName),
                        e);
            }
            drainQueue();
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private void syncTerminalFieldsIfNeeded(RightHandMediaTask task, boolean billingWon) {
        if (!billingWon) {
            RightHandMediaTask dbTask = rightHandMediaTaskMapper.selectById(task.getId());
            if (dbTask != null) {
                task.setStatus(dbTask.getStatus());
                task.setBillingStatus(dbTask.getBillingStatus());
                task.setErrorMessage(dbTask.getErrorMessage());
                task.setErrorDetailJson(dbTask.getErrorDetailJson());
                task.setTerminalTime(dbTask.getTerminalTime());
                task.setOriginUrl(dbTask.getOriginUrl());
                task.setResultText(dbTask.getResultText());
                task.setOssUrl(dbTask.getOssUrl());
            }
        }
    }

    private void refundFrozenIfNeeded(RightHandMediaTask task, String reason) {
        boolean refunded = false;
        try {
            refunded = billingFacadeService.refundBilling(task);
        } catch (Exception refundEx) {
            log.error(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.95", task.getId()),
                    refundEx);
        }
        if (!refunded && task.getUserId() != null && task.getFrozenAmount() != null) {
            try {
                if (task.getFrozenAmount().compareTo(BigDecimal.ZERO) > 0) {
                    accountUpdateService.refund(
                            task.getUserId(), task.getFrozenAmount(), task.getBillingTraceId(), "refund", reason);
                }
                mediaSubmissionAdmissionGate.releaseAfterOrphanRefund(task);
            } catch (Exception directEx) {
                log.error(
                        Messages.get(
                                "log.application_core.media.service.impl.media_generation_service_impl.96",
                                task.getBillingTraceId()),
                        directEx);
            }
        }
    }

    private void doSubmitToProvider(RightHandMediaTask task) {
        doSubmitToProvider(task, null);
    }

    private void doSubmitToProvider(RightHandMediaTask task, MediaTextGenerateRequest liveTextRequest) {
        long submitStartMs = System.currentTimeMillis();
        ProviderSubmitResult submitResult = null;
        MediaProviderRouteHealth.Attempt routeAttempt = MediaProviderRouteHealth.Attempt.NONE;
        boolean providerCallEntered = false;
        boolean textProviderEvidencePreexisting =
                MediaType.TEXT.name().equals(task.getMediaType()) && task.getUpstreamAcceptTime() != null;
        boolean textProviderStartMarkedThisAttempt = false;
        boolean synchronousExecution = MediaType.TEXT.name().equals(task.getMediaType());
        try (var requestLog = cn.tolim.righthand.application.core.model.requestlog.ModelRequestLogCapture.task(task);
                var executionTransport =
                        cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope.open();
                var imageInputs = MediaType.IMAGE.name().equals(task.getMediaType())
                        ? cn.tolim.righthand.application.core.media.provider.ImageInputExecutionScope.open(task.getId())
                        : null) {
            AiModelConfigVo imageModelConfig = null;
            AiModelConfigVo audioModelConfig = null;
            ImageProviderClient imageClient = null;
            if (MediaType.IMAGE.name().equals(task.getMediaType())) {
                imageModelConfig = resolveTaskModelConfig(task);
                if (imageModelConfig == null)
                    throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
                imageClient = resolveImageClient(task.getModelName(), imageModelConfig);
                synchronousExecution = imageClient.usesSynchronousExecution(imageModelConfig);
            }
            if (MediaType.AUDIO.name().equals(task.getMediaType())) {
                audioModelConfig = resolveTaskModelConfig(task);
                if (audioModelConfig == null)
                    throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
                var audioRequest = JSONUtil.toBean(task.getRequestJson(), MediaAudioGenerateRequest.class);
                synchronousExecution = resolveAudioClient(task.getModelName(), audioModelConfig)
                        .usesSynchronousExecution(audioModelConfig, audioRequest);
            }
            concurrencyLimiter.activate(
                    task, synchronousExecution, executionTransport == null ? null : executionTransport::cancel);
            if (cn.tolim.righthand.application.core.compose.ComposeConstants.MEDIA_TYPE_COMPOSE.equals(
                    task.getMediaType())) {
                mediaSubmissionAdmissionGate.admitBeforeProvider(task);
                concurrencyLimiter.requireOwned(task);
                providerCallEntered = true;
                doSubmitComposeToProvider(task);
                return;
            }
            AiModelConfigVo modelConfig = imageModelConfig != null
                    ? imageModelConfig
                    : audioModelConfig != null ? audioModelConfig : resolveTaskModelConfig(task);
            if (modelConfig == null) {
                throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(
                        Messages.get("error.application_core.agent.agent_model_resolver.2"));
            }
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.97",
                        task.getId(),
                        task.getModelName()));
            }
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.98",
                    task.getId(),
                    task.getProtocol(),
                    task.getModelName()));
            submitStartMs = System.currentTimeMillis();
            boolean heartOrchestrated =
                    cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes.isHeart(
                            modelConfig.getInvocationMode());
            if (heartOrchestrated) {
                routeAttempt = providerRouteHealth.admit(modelConfig);
                mediaSubmissionAdmissionGate.admitBeforeProvider(task);
                concurrencyLimiter.requireOwned(task);
                providerCallEntered = true;
                submitResult = heartOrchestrationService.submit(task, modelConfig);
            } else if (Objects.equals(task.getMediaType(), MediaType.IMAGE.name())) {
                var imagePayload = JSONUtil.parseObj(task.getRequestJson());
                MediaImageGenerateRequest imgReq = imagePayload.toBean(MediaImageGenerateRequest.class);
                var storedReferences = imagePayload.getJSONArray(MediaTaskPayloadSanitizer.STORED_REFERENCE_IMAGES);
                if (storedReferences != null && !storedReferences.isEmpty())
                    imgReq.setStoredReferenceImages(storedReferences.toList(String.class));
                var managedReferences = imagePayload.getJSONObject(MediaTaskPayloadSanitizer.MANAGED_REFERENCE_IMAGES);
                if (managedReferences != null && !managedReferences.isEmpty()) {
                    Map<String, String> references = new LinkedHashMap<>();
                    managedReferences.forEach((url, reference) -> {
                        if (reference instanceof String value) references.put(url, value);
                    });
                    imgReq.setUserId(task.getUserId());
                    imgReq.setManagedReferenceImages(references);
                }
                var deliveryImages = imagePayload.getJSONObject(MediaTaskPayloadSanitizer.DELIVERY_AUTHORIZED_IMAGES);
                if (deliveryImages != null && !deliveryImages.isEmpty()) {
                    Map<String, cn.tolim.righthand.application.core.media.dto.AuthorizedImageAssetSnapshot> references =
                            new LinkedHashMap<>();
                    deliveryImages.forEach((url, value) -> references.put(
                            url,
                            JSONUtil.toBean(
                                    JSONUtil.toJsonStr(value),
                                    cn.tolim.righthand.application.core.media.dto.AuthorizedImageAssetSnapshot.class)));
                    imgReq.setDeliveryAuthorizedReferenceImages(references);
                }
                modelOutboundResourcePreparer.prepare(
                        modelConfig, imgReq, imageClient.inputDelivery(modelConfig, imgReq));
                cn.tolim.righthand.application.core.media.security.PromptConfidentialityPolicy.protectMediaRequest(
                        imgReq);
                ImageProviderClient client = imageClient;
                routeAttempt = providerRouteHealth.admit(modelConfig);
                mediaSubmissionAdmissionGate.admitBeforeProvider(task);
                concurrencyLimiter.requireOwned(task);
                providerCallEntered = true;
                submitResult = client.submit(modelConfig, imgReq);
            } else if (Objects.equals(task.getMediaType(), MediaType.VIDEO.name())) {
                MediaVideoGenerateRequest vidReq =
                        JSONUtil.toBean(task.getRequestJson(), MediaVideoGenerateRequest.class);
                AgnesVideoProviderClient.validateLegacyReferenceInputs(modelConfig, vidReq);
                if (vidReq.sourceVideoIds() != null && !vidReq.sourceVideoIds().isEmpty()) {
                    vidReq.setUserId(task.getUserId());
                    vidReq.setProjectId(task.getProjectId());
                    if (vidReq.getOptions() != null) {
                        Map<String, Object> replayOptions = new LinkedHashMap<>(vidReq.getOptions());
                        replayOptions.remove("referenceVideos");
                        replayOptions.remove("referenceVideoDurations");
                        replayOptions.remove("referenceVideoSeconds");
                        vidReq.setOptions(replayOptions);
                    }
                    referenceVideoRecordResolver.resolveAndApply(vidReq, task.getUserId(), true);
                    ModelInputCapabilityValidator.validateVideo(modelConfig, vidReq);
                }
                if (vidReq.getBackgroundImageResourceId() != null) {
                    vidReq.setUserId(task.getUserId());
                    vidReq.setProjectId(task.getProjectId());
                    referenceVideoRecordResolver.resolveBackgroundImage(vidReq, task.getUserId());
                }
                if (videoInputAspectRatioNormalizer.normalize(modelConfig, vidReq)) {
                    task.setRequestJson(MediaTaskPayloadSanitizer.serializeRequest(vidReq));
                    requiresNewTxTemplate.executeWithoutResult(s -> updateTaskWithPayloadArchive(task));
                }
                VideoProviderClient client = resolveVideoClient(vidReq.getModelName(), modelConfig);
                if (client
                        instanceof
                        cn.tolim.righthand.application.core.media.provider.impl.MinimaxH3RegenerationProviderClient) {
                    vidReq.setUserId(task.getUserId());
                    vidReq.setProjectId(task.getProjectId());
                    resolveVideoRegenerationSource(client, modelConfig, vidReq);
                }
                vidReq.setProviderIdempotencyKey(
                        "dmc-h3-video".equalsIgnoreCase(modelConfig.getProtocol())
                                ? "right-hand-dmc-" + task.getId()
                                : "right-hand-media-" + task.getId());
                client.prepareSubmitRequest(modelConfig, vidReq, task.getId(), task.getBillingTraceId());
                if ("dmc-h3-video".equalsIgnoreCase(modelConfig.getProtocol())) {
                    vidReq.setProviderIdempotencyKey("right-hand-dmc-" + task.getId());
                }
                if (client.requiresVerifiedMetadataForQuote()) {
                    client.normalizeRequest(modelConfig, vidReq);
                }
                modelOutboundResourcePreparer.prepare(modelConfig, vidReq);
                cn.tolim.righthand.application.core.media.security.PromptConfidentialityPolicy.protectMediaRequest(
                        vidReq);
                routeAttempt = providerRouteHealth.admit(modelConfig);
                mediaSubmissionAdmissionGate.admitBeforeProvider(task);
                concurrencyLimiter.requireOwned(task);
                providerCallEntered = true;
                submitResult = client.submit(modelConfig, vidReq);
            } else if (Objects.equals(task.getMediaType(), MediaType.AUDIO.name())) {
                cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest audioReq = JSONUtil.toBean(
                        task.getRequestJson(),
                        cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest.class);
                audioReq.setUserId(task.getUserId());
                modelOutboundResourcePreparer.prepare(modelConfig, audioReq);
                cn.tolim.righthand.application.core.media.provider.AudioProviderClient audioClient =
                        resolveAudioClient(audioReq.getModelName(), modelConfig);
                routeAttempt = providerRouteHealth.admit(modelConfig);
                mediaSubmissionAdmissionGate.admitBeforeProvider(task);
                concurrencyLimiter.requireOwned(task);
                providerCallEntered = true;
                submitResult = audioClient.submit(modelConfig, audioReq);
            } else if (Objects.equals(task.getMediaType(), MediaType.TEXT.name())) {
                MediaTextGenerateRequest textReq = liveTextRequest != null
                        ? liveTextRequest
                        : JSONUtil.toBean(task.getRequestJson(), MediaTextGenerateRequest.class);
                restoreTextTurnContext(textReq);
                prepareOpenAiBackgroundContext(modelConfig, textReq, task.getUserId());
                modelOutboundResourcePreparer.prepare(modelConfig, textReq);
                TextProviderClient client = resolveTextClient(textReq.getModelName(), modelConfig);
                TextGenerationControl.normalize(textReq, false);
                client.validateProviderConfiguration(modelConfig, textReq);
                client.validateRequest(modelConfig, textReq);
                client.validateNativeNonStream(textReq);
                boolean useNonStream = !TextGenerationControl.isStreaming(textReq);
                log.info(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.99",
                        task.getId(),
                        useNonStream ? "NON_STREAM" : "STREAM"));
                routeAttempt = providerRouteHealth.admit(modelConfig);
                markTextProviderCallStarted(task, textReq);
                textProviderStartMarkedThisAttempt = true;
                mediaSubmissionAdmissionGate.admitBeforeProvider(task);
                concurrencyLimiter.requireOwned(task);
                providerCallEntered = true;
                publishAssistantTextStreamSafely(task, textReq, "STARTED", null);
                submitResult = useNonStream
                        ? client.chatSync(modelConfig, textReq)
                        : client.submit(
                                modelConfig,
                                textReq,
                                delta -> publishAssistantTextStreamSafely(task, textReq, "TEXT", delta),
                                delta -> publishAssistantTextStreamSafely(task, textReq, "REASONING", delta),
                                delta -> publishAssistantTextStreamSafely(task, textReq, "PROVIDER_REASONING", delta),
                                new cn.tolim.righthand.application.core.runtime.assistant.NativeAssistantReplyPreview(
                                        textReq.getAssistantNativeToolBindingsJson())::accept);
            } else {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.41"));
            }
            if (submitResult != null
                    && submitResult.isCapacityRejected()
                    && "canvas_node".equals(task.getBizTaskType())
                    && MediaType.VIDEO.name().equals(task.getMediaType())) {
                if (taskCompletionService.deferCanvasVideoForProviderCapacity(
                        task.getId(), task.getExecutionPermitToken())) {
                    task.setStatus(MediaTaskStatus.QUEUED.name());
                    task.setExecutionPermitToken(null);
                    log.info(Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.100", task.getId()));
                } else {
                    syncTerminalFieldsIfNeeded(task, false);
                }
                return;
            }
            providerRouteHealth.response(routeAttempt, submitResult);
            routeAttempt = MediaProviderRouteHealth.Attempt.NONE;
            long submitElapsedMs = System.currentTimeMillis() - submitStartMs;
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.101",
                    task.getId(),
                    task.getModelName(),
                    submitElapsedMs));
            if (submitElapsedMs > SLOW_SUBMIT_WARN_MS) {
                log.warn(Messages.get(
                        "log.application_core.media.service.impl.media_generation_service_impl.102",
                        task.getId(),
                        task.getModelName(),
                        submitElapsedMs,
                        SLOW_SUBMIT_WARN_MS));
            }
            MediaSubmissionEvidenceVerdict receiptVerdict =
                    mediaSubmissionReconciliationService.recordProviderReceipt(task, submitResult);
            if (receiptVerdict == MediaSubmissionEvidenceVerdict.UNKNOWN) {
                finishInterruptedSubmission(
                        task,
                        new ProviderSubmissionOutcomeUnknownException(
                                submitResult == null ? null : submitResult.getSubmissionErrorMessage()));
                return;
            }
            if (confirmedSubmissionFailure(submitResult)) {
                taskCompletionService.completeSubmissionFailure(task.getId(), submitResult);
                return;
            }
            final ProviderSubmitResult sr = submitResult;
            boolean terminalWon = Boolean.TRUE.equals(requiresNewTxTemplate.execute(s -> {
                boolean won = handleSubmitResult(task, sr);
                if (Objects.equals(task.getMediaType(), MediaType.TEXT.name())
                        && task.getBillingStatus() == null
                        && sr != null
                        && ProviderUsageSupport.hasAnyProviderUsage(sr.getUsage())) {
                    persistUsageForExemptTask(task, sr.getUsage());
                }
                updateTaskWithPayloadArchive(task, won);
                return won;
            }));
            if (terminalWon && MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())) {
                if (mediaEtaRecorder != null) {
                    mediaEtaRecorder.recordSuccess(task);
                }
                try {
                    persistOssIfNeeded(task);
                    tryInvokeGenResultCallback(task);
                    requiresNewTxTemplate.executeWithoutResult(s -> updateTaskWithPayloadArchive(task));
                    if (StringUtils.isNotBlank(task.getOssUrl())) {
                        publishOssPersistedEventSafely(task);
                    }
                } catch (Exception ossEx) {
                    log.error(
                            Messages.get(
                                    "log.application_core.media.service.impl.media_generation_service_impl.103",
                                    task.getId()),
                            ossEx);
                }
            }
            if (terminalWon
                    && (MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                            || MediaTaskStatus.FAILED.name().equals(task.getStatus()))) {
                cleanupNormalizedVideoInputs(task);
                publishTextTaskCompletedSafely(task);
            }
        } catch (MediaSubmissionDeferredException deferred) {
            if (MediaType.TEXT.name().equals(task.getMediaType())) {
                if (textProviderEvidencePreexisting
                        || textProviderStartMarkedThisAttempt && !clearDeferredTextStartMarker(task)) {
                    finishInterruptedSubmission(task, deferred);
                    return;
                }
            }
            boolean requeued = taskCompletionService.deferUnsubmittedTask(task.getId());
            log.info("budget-managed media submission deferred, taskId={}, requeued={}", task.getId(), requeued);
            if (!requeued) {
                RightHandMediaTask current = rightHandMediaTaskMapper.selectById(task.getId());
                if (current != null) {
                    task.setStatus(current.getStatus());
                    task.setBillingStatus(current.getBillingStatus());
                }
            }
            return;

        } catch (ProviderSubmissionOutcomeUnknownException ex) {
            finishInterruptedSubmission(task, ex);
        } catch (Exception ex) {
            if (providerCallEntered) providerRouteHealth.failed(routeAttempt, ex, task.getErrorDetailJson());
            if ((providerCallEntered || textProviderEvidencePreexisting)
                    && (textProviderEvidencePreexisting
                            || !cn.tolim.righthand.application.core.media.provider.ProviderSubmissionFailures
                                    .definitelyRejected(task.getProtocol(), ex))
                    && !(MediaType.TEXT.name().equals(task.getMediaType())
                            && ex
                                    instanceof
                                    cn.tolim.righthand.application.core.media.provider
                                            .TextResponseValidationException)) {
                finishInterruptedSubmission(task, ex);
                return;
            }
            long submitElapsedMs = System.currentTimeMillis() - submitStartMs;
            boolean textTask = MediaType.TEXT.name().equals(task.getMediaType());
            boolean klingRejected = !textTask && klingSubmissionFailureRecorder.record(task, ex);
            if (textTask) {
                log.error(
                        "text submit failed, taskId={}, model={}, elapsedMs={}, errorType={}",
                        task.getId(),
                        task.getModelName(),
                        submitElapsedMs,
                        ex.getClass().getSimpleName());
            } else if (klingRejected) {
                log.warn(
                        "media submit rejected, taskId={}, model={}, elapsedMs={}, reason={}",
                        task.getId(),
                        task.getModelName(),
                        submitElapsedMs,
                        ex.getMessage());
            } else {
                log.error(
                        "media submit failed, taskId={}, model={}, elapsedMs={}, status=FAIL",
                        task.getId(),
                        task.getModelName(),
                        submitElapsedMs,
                        ex);
            }
            task.setStatus(MediaTaskStatus.FAILED.name());
            String evidenceSnapshot = textTask
                    ? ex
                                    instanceof
                                    cn.tolim.righthand.application.core.media.provider.TextResponseValidationException
                                            invalid
                            ? invalid.getTaskErrorJson()
                            : TextFailureBillingPolicy.snapshotFrom(ex)
                    : TextFailureBillingPolicy.snapshotFrom(ex);
            if (evidenceSnapshot != null) {
                task.setErrorDetailJson(evidenceSnapshot);
            } else if (TaskErrorSnapshot.read(task.getErrorDetailJson()) == null) {
                task.setErrorDetailJson(TaskErrorSnapshot.write(
                        ErrorNormalizer.normalize(String.valueOf(task.getId()), null, task.getModelName(), ex)));
            }
            task.setErrorMessage(
                    textTask
                            ? ProviderErrorSanitizer.safeMessage(
                                    ex.getMessage(),
                                    Messages.get(
                                            "error.application_core.media.service.impl.media_generation_service_impl.84"))
                            : StringUtils.defaultIfBlank(
                                    ex.getMessage(),
                                    Messages.get(
                                            "error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12")));
            Map<String, Object> failedUsage = submitResult == null ? null : submitResult.getUsage();
            task.setErrorDetailJson(TextFailureBillingPolicy.withObservedUsage(task.getErrorDetailJson(), failedUsage));
            boolean hasProviderUsage = ProviderUsageSupport.hasAnyProviderUsage(failedUsage);
            boolean textDefinitelyNotSentThisAttempt = textTask
                    && !providerCallEntered
                    && textProviderStartMarkedThisAttempt
                    && !textProviderEvidencePreexisting;
            boolean settleProviderCall = textTask
                    && TextFailureBillingPolicy.shouldSettle(
                            false,
                            task.getUpstreamAcceptTime() != null && !textDefinitelyNotSentThisAttempt,
                            task.getProtocol(),
                            task.getErrorDetailJson(),
                            failedUsage);
            try {
                requiresNewTxTemplate.executeWithoutResult(s -> {
                    boolean billingThrew = false;
                    boolean billingWon = false;
                    try {
                        if (textTask && task.getBillingStatus() == null) {
                            billingWon = true;
                        } else {
                            billingWon = settleProviderCall
                                    ? billingFacadeService.settleBilling(task, failedUsage)
                                    : billingFacadeService.refundBilling(task);
                        }
                    } catch (Exception billingEx) {
                        billingThrew = true;
                        log.error(
                                Messages.get(
                                        "log.application_core.media.service.impl.media_generation_service_impl.104",
                                        task.getId()),
                                billingEx);
                    }
                    if (!billingThrew) {
                        syncTerminalFieldsIfNeeded(task, billingWon);
                    } else {
                        task.setStatus(MediaTaskStatus.FAILED.name());
                    }
                    if (textTask
                            && task.getBillingStatus() == null
                            && ProviderUsageSupport.hasAnyProviderUsage(failedUsage)) {
                        persistUsageForExemptTask(task, failedUsage);
                    }
                    updateTaskWithPayloadArchive(task);
                });
            } catch (Exception updEx) {
                log.error(
                        Messages.get(
                                "log.application_core.media.service.impl.media_generation_service_impl.105",
                                task.getId()),
                        updEx);
            }
            cleanupNormalizedVideoInputs(task);
            releaseConcurrencyAfterCompletion(task);
            publishTextTaskCompletedSafely(task);
            if (ex instanceof TextTaskExecutionRejectedException rejected) {
                throw rejected;
            }
        } finally {
            providerRouteHealth.abandoned(routeAttempt);
            closeSynchronousExecutionSafely(task);
        }
    }

    private void finishInterruptedSubmission(RightHandMediaTask task, Exception cause) {
        RightHandMediaTask current = rightHandMediaTaskMapper.selectById(task.getId());
        if (current == null) return;
        if (List.of("SUCCEEDED", "FAILED", "CANCELLED").contains(current.getStatus())) {
            syncTerminalFieldsIfNeeded(task, false);
            return;
        }
        boolean recoverable = mediaSubmissionReconciliationService.hasRecoverableReceipt(current);
        if (StrUtil.isBlank(current.getProviderTaskId()) && !recoverable) {
            var reason = MediaType.TEXT.name().equals(current.getMediaType())
                    ? cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason.SYNCHRONOUS_INTERRUPTED
                    : cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason.SUBMISSION_FAILED;
            TaskErrorResult taskError = cause == null
                    ? null
                    : ErrorNormalizer.normalize(null, current.getProtocol(), current.getModelName(), cause);
            if (taskError == null || TaskErrorPresentation.isGeneric(taskError)) {
                taskError =
                        TaskErrorResult.of(TaskErrorCode.TASK_INTERRUPTED, cause == null ? null : cause.getMessage());
            }
            taskCompletionService.completeExecutionFailure(
                    current.getId(), current.getExecutionPermitToken(), null, reason, "生成请求失败，本次任务已结束并退还积分", taskError);
            syncTerminalFieldsIfNeeded(task, false);
            return;
        }
        if (StrUtil.isNotBlank(current.getProviderTaskId())) {
            taskDispatchService.attachAcceptedProviderTask(current.getId(), current.getProviderTaskId());
            syncTerminalFieldsIfNeeded(task, false);
            return;
        }

        try {
            mediaSubmissionReconciliationService.recordOutcomeUnknown(task, cause);
        } catch (RuntimeException journalError) {
            log.error(
                    "submission reconciliation evidence journal failed, taskId={}, errorType={}",
                    task.getId(),
                    journalError.getClass().getSimpleName(),
                    journalError);
        }
        try {
            if (BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType()))
                mediaSubmissionAdmissionGate.markOutcomeUnknown(task);
        } catch (RuntimeException reconciliationError) {
            log.error(
                    "budget submission reconciliation marker failed, taskId={}, errorType={}",
                    task.getId(),
                    reconciliationError.getClass().getSimpleName(),
                    reconciliationError);
        }
        String message =
                cause instanceof ProviderSubmissionOutcomeUnknownException ? cause.getMessage() : "上游提交结果待核实，请勿重复提交";
        try {
            requiresNewTxTemplate.executeWithoutResult(status -> rightHandMediaTaskMapper.update(
                    null,
                    new LambdaUpdateWrapper<RightHandMediaTask>()
                            .eq(RightHandMediaTask::getId, task.getId())
                            .notIn(
                                    RightHandMediaTask::getStatus,
                                    MediaTaskStatus.SUCCEEDED.name(),
                                    MediaTaskStatus.FAILED.name(),
                                    MediaTaskStatus.CANCELLED.name())
                            .set(RightHandMediaTask::getErrorMessage, message)
                            .set(RightHandMediaTask::getUpdateTime, new Date())));
        } catch (RuntimeException persistenceError) {
            log.error(
                    "submission reconciliation task marker failed, taskId={}, errorType={}",
                    task.getId(),
                    persistenceError.getClass().getSimpleName(),
                    persistenceError);
        }
        try {
            syncTerminalFieldsIfNeeded(task, false);
        } catch (RuntimeException reloadError) {
            log.error(
                    "submission reconciliation durable task reload failed, taskId={}, errorType={}",
                    task.getId(),
                    reloadError.getClass().getSimpleName(),
                    reloadError);
        }
        log.error(
                "provider submission outcome unknown; durable task remains non-terminal, taskId={}, errorType={}",
                task.getId(),
                cause == null ? "Unknown" : cause.getClass().getSimpleName());
    }

    @Override
    public boolean recoverReturnedSynchronousExecution(RightHandMediaTask task, ProviderSubmitResult receipt) {
        if (task == null
                || !MediaTaskStatus.PENDING.name().equals(task.getStatus())
                || StrUtil.isBlank(task.getExecutionPermitToken())
                || StrUtil.isNotBlank(task.getProviderTaskId())
                || StrUtil.isBlank(task.getProviderRouteSnapshotJson())) return false;
        var snapshot =
                cn.tolim.righthand.application.core.media.reconciliation.ProviderSubmissionReceiptSnapshot.capture(
                        receipt);
        if (snapshot == null
                || !snapshot.isReplayable()
                || snapshot.hasTerminalOutput()
                || snapshot.hasTerminalFailure()
                || StrUtil.isNotBlank(snapshot.getProviderTaskId())) return false;
        AiModelConfigVo config = resolveTaskModelConfig(task);
        if (config == null || !StringUtils.equalsIgnoreCase(task.getProtocol(), config.getProtocol())) return false;
        boolean synchronous = MediaType.TEXT.name().equals(task.getMediaType());
        if (MediaType.IMAGE.name().equals(task.getMediaType()))
            synchronous = resolveImageClient(task.getModelName(), config).usesSynchronousExecution(config);
        if (MediaType.AUDIO.name().equals(task.getMediaType()))
            synchronous = resolveAudioClient(task.getModelName(), config)
                    .usesSynchronousExecution(
                            config, JSONUtil.toBean(task.getRequestJson(), MediaAudioGenerateRequest.class));
        return synchronous && concurrencyLimiter.releaseReturnedSynchronous(task);
    }

    @Override
    public boolean applyRecordedProviderReceipt(Long taskId, ProviderSubmitResult receipt) {
        if (taskId == null || receipt == null) return false;
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null) return false;
        if (MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                || MediaTaskStatus.FAILED.name().equals(task.getStatus())
                || MediaTaskStatus.CANCELLED.name().equals(task.getStatus())) return true;
        if (confirmedSubmissionFailure(receipt)) {
            return taskCompletionService.completeSubmissionFailure(taskId, receipt);
        }
        boolean terminalWon = Boolean.TRUE.equals(requiresNewTxTemplate.execute(status -> {
            boolean won = handleSubmitResult(task, receipt);
            updateTaskWithPayloadArchive(task, won);
            return won;
        }));
        if (terminalWon && MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())) {
            try {
                persistOssIfNeeded(task);
                tryInvokeGenResultCallback(task);
                requiresNewTxTemplate.executeWithoutResult(status -> updateTaskWithPayloadArchive(task));
                if (StringUtils.isNotBlank(task.getOssUrl())) publishOssPersistedEventSafely(task);
            } catch (RuntimeException ex) {
                log.error(
                        "recorded receipt post-processing failed after terminal settlement, taskId={}, errorType={}",
                        taskId,
                        ex.getClass().getSimpleName(),
                        ex);
            }
        }
        if (terminalWon
                && (MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                        || MediaTaskStatus.FAILED.name().equals(task.getStatus()))) {
            cleanupNormalizedVideoInputs(task);
            publishTextTaskCompletedSafely(task);
        }
        return terminalWon;
    }

    private static boolean confirmedSubmissionFailure(ProviderSubmitResult receipt) {
        return receipt != null
                && cn.tolim.righthand.application.core.media.reconciliation.ProviderSubmissionReceiptSnapshot.capture(
                                receipt)
                        .hasTerminalFailure();
    }

    private static ProviderTaskResult confirmedFailureTerminal(ProviderSubmitResult receipt) {
        return ProviderTaskResult.builder()
                .status(MediaTaskStatus.FAILED.name())
                .errorMessage(ProviderErrorSanitizer.safeMessage(
                        receipt.getSubmissionErrorMessage(),
                        Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.85",
                                receipt.getConfirmedFailureCode())))
                .taskError(TaskErrorSnapshot.read(receipt.getErrorDetailJson()))
                .providerStatus(receipt.getConfirmedFailureCode())
                .querySuccessful(Boolean.TRUE)
                .terminalConfirmed(Boolean.TRUE)
                .build();
    }

    private void markTextProviderCallStarted(RightHandMediaTask task, MediaTextGenerateRequest request) {
        Date startedAt = new Date((System.currentTimeMillis() / 1000L) * 1000L);
        int rows;
        try {
            rows = Optional.ofNullable(requiresNewTxTemplate.execute(status -> {
                        if (request != null
                                && !Boolean.TRUE.equals(request.getBillingExempt())
                                && StrUtil.isNotBlank(request.getBillingAttemptId())) {
                            extractBillingService.assertRollingTextCallExecution(
                                    request.getBizTaskId(), task.getUserId(), request.getBillingAttemptId());
                        }
                        LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
                        update.eq(RightHandMediaTask::getId, task.getId());
                        update.eq(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name());
                        update.isNull(RightHandMediaTask::getUpstreamAcceptTime);
                        update.set(RightHandMediaTask::getUpstreamAcceptTime, startedAt);
                        update.set(RightHandMediaTask::getUpdateTime, startedAt);
                        return rightHandMediaTaskMapper.update(null, update);
                    }))
                    .orElse(0);
        } catch (TextTaskExecutionRejectedException rejected) {
            throw rejected;
        } catch (RuntimeException markerError) {
            log.warn(
                    "text provider start marker outcome unknown, taskId={}, errorType={}",
                    task.getId(),
                    markerError.getClass().getSimpleName());
            throw new ProviderSubmissionOutcomeUnknownException();
        }
        if (rows != 1) {
            try {
                RightHandMediaTask durable = rightHandMediaTaskMapper.selectById(task.getId());
                if (durable != null && durable.getUpstreamAcceptTime() != null) {
                    task.setUpstreamAcceptTime(durable.getUpstreamAcceptTime());
                }
            } catch (RuntimeException reloadError) {
                log.warn(
                        "text provider start marker reload failed, taskId={}, errorType={}",
                        task.getId(),
                        reloadError.getClass().getSimpleName());
            }
            throw new ProviderSubmissionOutcomeUnknownException();
        }
        task.setUpstreamAcceptTime(startedAt);
    }

    private boolean clearDeferredTextStartMarker(RightHandMediaTask task) {
        if (task == null
                || task.getId() == null
                || task.getUpstreamAcceptTime() == null
                || !BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())) {
            return false;
        }
        Date expected = new Date((task.getUpstreamAcceptTime().getTime() / 1000L) * 1000L);
        int rows = Optional.ofNullable(requiresNewTxTemplate.execute(status -> {
                    LambdaUpdateWrapper<RightHandMediaTask> update = new LambdaUpdateWrapper<>();
                    update.eq(RightHandMediaTask::getId, task.getId());
                    update.eq(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name());
                    update.eq(RightHandMediaTask::getUpstreamAcceptTime, expected);
                    update.and(w -> w.isNull(RightHandMediaTask::getProviderTaskId)
                            .or()
                            .eq(RightHandMediaTask::getProviderTaskId, ""));
                    update.set(RightHandMediaTask::getUpstreamAcceptTime, null);
                    update.set(RightHandMediaTask::getUpdateTime, new Date());
                    return rightHandMediaTaskMapper.update(null, update);
                }))
                .orElse(0);
        if (rows == 1) {
            task.setUpstreamAcceptTime(null);
            return true;
        }
        return false;
    }

    private void publishAssistantTextStreamSafely(
            RightHandMediaTask task, MediaTextGenerateRequest request, String phase, String content) {
        if (task == null
                || !"ASSISTANT_RUNTIME_STEP".equals(task.getBizTaskType())
                || !Boolean.TRUE.equals(request.getStream())) return;
        if ("TEXT".equals(phase) && StrUtil.isBlank(request.getAssistantNativeToolBindingsJson())) return;
        if (("REASONING".equals(phase) || "PROVIDER_REASONING".equals(phase))
                && !Boolean.TRUE.equals(request.getIncludeReasoning())) return;
        try {
            applicationEventPublisher.publishEvent(new MediaTextStreamEvent(
                    this,
                    task.getId(),
                    task.getUserId(),
                    "PROVIDER_REASONING".equals(phase) ? "REASONING" : phase,
                    content,
                    "PROVIDER_REASONING".equals(phase)
                            ? "PROVIDER_REASONING"
                            : "REASONING".equals(phase) ? "PUBLIC_SUMMARY" : null));
        } catch (RuntimeException ignored) {
            log.warn("Assistant text stream observer unavailable, taskId={}", task.getId());
        }
    }

    private void publishTextTaskCompletedSafely(RightHandMediaTask task) {
        if (task == null
                || task.getId() == null
                || !MediaType.TEXT.name().equals(task.getMediaType())
                || !(MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                        || MediaTaskStatus.FAILED.name().equals(task.getStatus())
                        || MediaTaskStatus.CANCELLED.name().equals(task.getStatus()))) {
            return;
        }
        try {
            applicationEventPublisher.publishEvent(new MediaTaskCompletedEvent(this, task.getId(), task.getUserId()));
        } catch (Exception eventError) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.106",
                    task.getId(),
                    eventError.getClass().getSimpleName()));
        }
    }

    @EventListener
    public void onQueueSlotReleased(MediaQueueSlotReleasedEvent event) {
        drainQueue();
    }

    @EventListener
    public void onTaskCompleted(MediaTaskCompletedEvent event) {
        drainQueue();
        try {
            RightHandMediaTask task = rightHandMediaTaskMapper.selectById(event.getTaskId());
            if (Objects.nonNull(task)) {
                cleanupNormalizedVideoInputs(task);
            }
            if (Objects.nonNull(task)
                    && MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                    && StringUtils.isBlank(task.getOssUrl())
                    && StringUtils.isNotBlank(task.getOriginUrl())) {
                ensureOssPersisted(task.getId());
            }
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.107",
                    event.getTaskId(),
                    ex.getMessage()));
        }
    }

    private void cleanupNormalizedVideoInputs(RightHandMediaTask task) {
        if (Objects.isNull(task)
                || !MediaType.VIDEO.name().equals(task.getMediaType())
                || StrUtil.isBlank(task.getRequestJson())) {
            return;
        }
        try {
            MediaVideoGenerateRequest request = JSONUtil.toBean(task.getRequestJson(), MediaVideoGenerateRequest.class);
            if (!videoInputAspectRatioNormalizer.restoreAndCleanup(request)) {
                return;
            }
            task.setRequestJson(MediaTaskPayloadSanitizer.serializeRequest(request));
            requiresNewTxTemplate.executeWithoutResult(s -> updateTaskWithPayloadArchive(task));
        } catch (Exception ex) {
            log.warn(
                    Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.108",
                            task.getId(),
                            ex.getMessage()),
                    ex);
        }
    }

    private static final int DRAIN_QUEUE_SCAN_LIMIT = 50;

    private void drainQueue() {
        try {
            LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
            wrapper.select(
                    RightHandMediaTask::getId,
                    RightHandMediaTask::getUserId,
                    RightHandMediaTask::getModelName,
                    RightHandMediaTask::getMediaType,
                    RightHandMediaTask::getProtocol);
            wrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name());
            wrapper.and(w -> w.isNull(RightHandMediaTask::getNextPollTime)
                    .or()
                    .le(RightHandMediaTask::getNextPollTime, new Date()));
            wrapper.orderByAsc(RightHandMediaTask::getCreateTime, RightHandMediaTask::getId);
            wrapper.last("limit " + DRAIN_QUEUE_SCAN_LIMIT);
            List<RightHandMediaTask> candidates = rightHandMediaTaskMapper.selectList(wrapper);
            if (CollectionUtil.isEmpty(candidates)) {
                return;
            }
            for (RightHandMediaTask candidate : candidates) {
                if (rejectUnsupportedQueuedVideo(candidate)) continue;
                String executionPermit = concurrencyLimiter.reserve(candidate);
                boolean canRun = executionPermit != null;
                if (canRun) {
                    Long taskId = candidate.getId();
                    Long userId = candidate.getUserId();
                    String modelName = candidate.getModelName();
                    log.info(Messages.get(
                            "log.application_core.media.service.impl.media_generation_service_impl.109",
                            taskId,
                            userId,
                            modelName));
                    try {
                        threadPoolTaskExecutor.execute(
                                () -> drainQueueSubmit(taskId, userId, modelName, executionPermit));
                    } catch (Exception rejectEx) {
                        log.warn(
                                Messages.get(
                                        "log.application_core.media.service.impl.media_generation_service_impl.110",
                                        taskId,
                                        userId),
                                rejectEx);
                        concurrencyLimiter.abortReservation(executionPermit);
                    }
                    return;
                }
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.media.service.impl.media_generation_service_impl.111"), e);
        }
    }

    private boolean rejectUnsupportedQueuedVideo(RightHandMediaTask candidate) {
        if (!MediaType.VIDEO.name().equals(candidate.getMediaType())
                || !AgnesConstants.PROTOCOL_VIDEO.equalsIgnoreCase(candidate.getProtocol())
                || !AgnesConstants.DEFAULT_VIDEO_MODEL.equals(candidate.getModelName())) return false;
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(candidate.getId());
        if (task == null
                || !MediaTaskStatus.QUEUED.name().equals(task.getStatus())
                || StrUtil.isNotBlank(task.getProviderTaskId())
                || task.getUpstreamAcceptTime() != null
                || BillingBudgetContext.isBudgetManagedBizTaskType(task.getBizTaskType())) return false;
        MediaVideoGenerateRequest request;
        AiModelConfigVo model;
        try {
            request = JSONUtil.toBean(task.getRequestJson(), MediaVideoGenerateRequest.class);
            model = resolveTaskModelConfig(task);
        } catch (RuntimeException unavailable) {
            log.debug(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.112",
                    task.getId(),
                    unavailable.getClass().getSimpleName()));
            return false;
        }
        try {
            AgnesVideoProviderClient.validateLegacyReferenceInputs(model, request);
            return false;
        } catch (ServiceException unsupported) {
            return taskCompletionService.cancelQueuedTask(task.getId(), task.getUserId(), unsupported.getMessage());
        }
    }

    private void drainQueueSubmit(Long taskId, Long userId, String modelName, String executionPermit) {
        RightHandMediaTask task = rightHandMediaTaskMapper.selectById(taskId);
        if (task == null) {
            log.warn("drainQueue submit skipped, task not found, taskId={}", taskId);
            concurrencyLimiter.abortReservation(executionPermit);
            drainQueue();
            return;
        }
        if (!MediaTaskStatus.QUEUED.name().equals(task.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.113",
                    taskId,
                    task.getStatus()));
            concurrencyLimiter.abortReservation(executionPermit);
            drainQueue();
            return;
        }
        if (isCancelledStoryboardVideoParent(task)) {
            taskCompletionService.cancelQueuedTask(taskId, userId, "用户取消，未提交");
            concurrencyLimiter.abortReservation(executionPermit);
            drainQueue();
            return;
        }
        String userStr = task.getUserId() != null ? String.valueOf(task.getUserId()) : "";
        LambdaUpdateWrapper<RightHandMediaTask> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(RightHandMediaTask::getId, taskId);
        updateWrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name());
        updateWrapper.set(RightHandMediaTask::getStatus, MediaTaskStatus.PENDING.name());
        updateWrapper.set(RightHandMediaTask::getExecutionPermitToken, executionPermit);
        updateWrapper.set(RightHandMediaTask::getUpdateBy, userStr);
        updateWrapper.set(RightHandMediaTask::getUpdateTime, new Date());
        int rows = rightHandMediaTaskMapper.update(null, updateWrapper);
        if (rows == 0) {
            log.info(Messages.get("log.application_core.media.service.impl.media_generation_service_impl.114", taskId));
            concurrencyLimiter.abortReservation(executionPermit);
            drainQueue();
            return;
        }
        task.setExecutionPermitToken(executionPermit);
        task.setStatus(MediaTaskStatus.PENDING.name());
        doSubmitToProvider(task);
    }

    private boolean isCancelledStoryboardVideoParent(RightHandMediaTask task) {
        if (Objects.isNull(taskCancelFlagManager)
                || Objects.isNull(task)
                || !STORYBOARD_VIDEO_GENERATE_BIZ_TYPE.equals(task.getBizTaskType())) {
            return false;
        }
        Long parentTaskId = task.getParentTaskId();
        if (Objects.isNull(parentTaskId) && Objects.nonNull(task.getBizTaskId())) {
            parentTaskId = task.getBizTaskId()
                    / cn.tolim.righthand.application.core.rps.queue.MediaGenFanInSupport.BIZ_SEQ_PARENT_FACTOR;
        }
        return Objects.nonNull(parentTaskId) && parentTaskId > 0 && taskCancelFlagManager.isCancelled(parentTaskId);
    }

    private MediaTaskResponse toResponse(RightHandMediaTask task) {
        boolean protectedResultPending = isProtectedImageEditResultPending(task);
        String exposedStatus = protectedResultPending ? MediaTaskStatus.PROCESSING.name() : task.getStatus();
        Integer queuePosition = null;
        if (MediaTaskStatus.QUEUED.name().equals(exposedStatus)) {
            queuePosition = concurrencyLimiter.getQueuePosition(task.getUserId(), task.getId());
        }
        cn.tolim.righthand.application.core.media.dto.TaskEtaVO eta = protectedResultPending || mediaEtaService == null
                ? null
                : mediaEtaService.estimateMediaTask(task, queuePosition);
        boolean submissionAwaitingVerification = MediaTaskStatus.PENDING.name().equals(exposedStatus)
                && eta != null
                && "SUBMISSION_RESULT_UNKNOWN".equals(eta.getWaitReasonCode());
        String billingMode = null;
        if (task.getBillingSnapshotJson() != null
                && !task.getBillingSnapshotJson().isBlank()) {
            try {
                cn.tolim.righthand.application.core.billing.model.BillingSnapshot snapshot =
                        cn.hutool.json.JSONUtil.toBean(
                                task.getBillingSnapshotJson(),
                                cn.tolim.righthand.application.core.billing.model.BillingSnapshot.class);
                billingMode = snapshot.getBillingMode();
            } catch (Exception ignored) {
            }
        }
        String errorCode = null;
        String errorType = null;
        String errorSource = null;
        boolean retryable = false;
        String userMessage = protectedResultPending ? null : task.getErrorMessage();
        if (submissionAwaitingVerification) {
            errorCode = "SUBMISSION_RESULT_UNKNOWN";
            userMessage = "上游提交结果待核实，请勿重复生成";
        } else if (!protectedResultPending
                && (StringUtils.isNotBlank(task.getErrorMessage())
                        || StringUtils.isNotBlank(task.getErrorDetailJson()))) {
            TaskErrorResult normalized = TaskErrorSnapshot.fromTask(task);
            errorCode = normalized.getErrorCode();
            errorType = normalized.getErrorType();
            errorSource = normalized.getErrorSource();
            retryable = normalized.isRetryable();
            userMessage = normalized.getUserMessage();
        }
        MediaTextGenerateRequest.TextMessageItem toolResult =
                cn.tolim.righthand.application.core.media.provider.TextToolResultSupport.read(task);
        return MediaTaskResponse.builder()
                .taskId(task.getId())
                .mediaType(task.getMediaType())
                .protocol(task.getProtocol())
                .modelName(task.getModelName())
                .status(exposedStatus)
                .queuePosition(queuePosition)
                .eta(eta)
                .providerTaskId(task.getProviderTaskId())
                .dispatchMode(task.getDispatchMode())
                .originUrl(protectedResultPending ? null : task.getOriginUrl())
                .ossUrl(task.getOssUrl())
                .textContent(task.getResultText())
                .suggestedAspectRatio(
                        cn.tolim.righthand.application.core.media.provider.impl.MinimaxH3ContextIrClient.PROTOCOL
                                        .equals(task.getProtocol())
                                ? cn.tolim.righthand.application.core.media.provider.impl.MinimaxH3ContextIrClient
                                        .suggestedAspectRatio(task.getResponseJson())
                                : null)
                .toolMessage(toolResult)
                .toolContextAvailable(toolResult == null ? null : task.getLiveTextTurn() != null)
                .errorMessage(userMessage)
                .errorCode(errorCode)
                .errorType(errorType)
                .errorSource(errorSource)
                .userMessage(userMessage)
                .retryable(retryable)
                .billingStatus(task.getBillingStatus())
                .refundStatus(RefundStatusMapper.resolveWithFrozen(
                        exposedStatus,
                        task.getBillingStatus(),
                        task.getFrozenAmount() != null && task.getFrozenAmount().signum() > 0))
                .preHoldAmount(task.getFrozenAmount())
                .actualCost(task.getActualCost())
                .settlementUsageSource(settlementUsageSource(task))
                .billingMode(billingMode)
                .outputDurationSeconds(task.getOutputDurationSeconds())
                .audioOutputs(readAudioOutputs(task))
                .build();
    }

    private static String settlementUsageSource(RightHandMediaTask task) {
        return StrUtil.isBlank(task.getBillingSnapshotJson())
                ? null
                : JSONUtil.parseObj(task.getBillingSnapshotJson()).getStr("compositeUsageSource");
    }

    private List<cn.tolim.righthand.application.core.media.provider.AudioOutputItem> readAudioOutputs(
            RightHandMediaTask task) {
        if (!MediaType.AUDIO.name().equals(task.getMediaType())
                || !MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())) return null;
        List<cn.tolim.righthand.application.core.media.provider.AudioOutputItem> outputs = new ArrayList<>();
        for (RightHandMediaResult row : selectOrderedTaskResults(task.getId())) {
            if (row.getMetadataJson() == null) continue;
            var item = com.alibaba.fastjson2.JSON.parseObject(
                    row.getMetadataJson(), cn.tolim.righthand.application.core.media.provider.AudioOutputItem.class);
            if (item == null || item.getRole() == null) continue;
            if (item.getMetadata() != null) {
                item.getMetadata().remove("officialAudioComplete");
                item.getMetadata().remove("officialAudioUsage");
            }
            item.setUrl(StringUtils.isNotBlank(row.getOssUrl()) ? row.getOssUrl() : row.getOriginUrl());
            outputs.add(item);
        }
        return outputs;
    }

    private static boolean isProtectedImageEditResultPending(RightHandMediaTask task) {
        if (task == null
                || !MediaType.IMAGE.name().equals(task.getMediaType())
                || !MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus())
                || StringUtils.isNotBlank(task.getOssUrl())
                || StringUtils.isBlank(task.getRequestJson())) {
            return false;
        }
        try {
            MediaImageGenerateRequest request = JSONUtil.toBean(task.getRequestJson(), MediaImageGenerateRequest.class);
            return cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.requiresResultProtection(
                            request)
                    || isLayerDecomposition(request);
        } catch (RuntimeException ex) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.media_generation_service_impl.115",
                    task.getId(),
                    ex.getClass().getSimpleName()));
            return task.getRequestJson().contains("image_inpainting")
                    || task.getRequestJson().contains("image_outpainting")
                    || task.getRequestJson().contains("image_layer_decomposition");
        }
    }

    private record OriginDownloadSource(String url, boolean managedStorage) {}

    private static OriginDownloadSource resolveOriginDownloadSource(String originUrl) {
        String value = StringUtils.trimToNull(originUrl);
        if (value == null)
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.42"));
        URI parsed;
        try {
            parsed = URI.create(value);
            if (parsed.isAbsolute()) return new OriginDownloadSource(requireHttpUrl(value), false);
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.42"));
        }
        String decodedPath = parsed.getPath();
        if (!value.startsWith("/")
                || value.startsWith("//")
                || value.contains("..")
                || value.contains("\\")
                || value.contains("?")
                || value.contains("#")
                || value.chars().anyMatch(Character::isISOControl)
                || StringUtils.isBlank(decodedPath)
                || !decodedPath.startsWith("/")
                || decodedPath.startsWith("//")
                || decodedPath.contains("..")
                || decodedPath.contains("\\")
                || decodedPath.chars().anyMatch(Character::isISOControl)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.42"));
        }
        OssTemplate storage;
        try {
            storage = SpringUtils.getBean(OssTemplate.class);
        } catch (RuntimeException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.43"));
        }
        if (storage == null || !storage.isManagedResourceUrl(value)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.42"));
        }
        String readable = storage.getSignedUrl(value, 600);
        if (StringUtils.isBlank(readable) || readable.equals(value)) {
            readable = storage.getModelSignedUrl(value);
        }
        return new OriginDownloadSource(requireHttpUrl(readable), true);
    }

    private static void validateAndNormalizeProtectedImageEdit(
            MediaImageGenerateRequest request, AiModelConfigVo modelConfig, boolean verifyMetadata) {
        if (!cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.requiresResultProtection(
                request)) {
            return;
        }
        cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.PreparedProtection protection =
                verifyMetadata
                        ? cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport
                                .prepareResultProtection(request)
                        : null;
        cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.Dimensions trusted = protection == null
                ? cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport
                        .validateAuthorizedEditMetadata(request)
                : new cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.Dimensions(
                        protection.source().getWidth(), protection.source().getHeight());
        if (!verifyMetadata
                && cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.isOutpainting(request)) {
            cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.validateExpand(request, trusted);
        }
        int width;
        int height;
        if (cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.isOutpainting(request)) {
            width = request.getTargetWidth();
            height = request.getTargetHeight();
        } else {
            width = protection == null ? trusted.width() : protection.source().getWidth();
            height = protection == null ? trusted.height() : protection.source().getHeight();
        }
        String expected = width + "x" + height;
        if (StringUtils.isNotBlank(request.getSize())
                && !expected.equals(normalizeImageDimensions(request.getSize()))) {
            throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.86"));
        }
        Map<String, Object> options = request.getOptions();
        if (options != null) {
            Object optionSize = options.get("size");
            if (optionSize != null && !expected.equals(normalizeImageDimensions(String.valueOf(optionSize)))) {
                throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.87"));
            }
            Object ratio =
                    options.containsKey("aspectRatio") ? options.get("aspectRatio") : options.get("aspect_ratio");
            if (ratio != null && !matchesImageRatio(width, height, String.valueOf(ratio))) {
                throw MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.reject(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.88"));
            }
        }
        applyProtectedOutputSize(request, modelConfig, expected);
    }

    private static void applyProtectedOutputSize(
            MediaImageGenerateRequest request, AiModelConfigVo modelConfig, String expected) {
        if (modelConfig == null
                || modelConfig.getResolvedDefinition() == null
                || !ModelParameterValidator.parameterPaths(modelConfig.getResolvedDefinition())
                        .contains("size")) return;
        JsonNode capability = ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson());
        var sizes = ModelCapabilityResolver.readImageSceneOptions(
                modelConfig, "imageEdit", ModelCapabilityResolver.KEY_SIZE_OPTIONS);
        if (!sizes.isEmpty()) {
            if (sizes.stream().anyMatch(size -> expected.equalsIgnoreCase(size))) {
                request.setSize(expected);
            } else {
                String[] dimensions = expected.split("x");
                String closest =
                        closestImageSize(Integer.parseInt(dimensions[0]), Integer.parseInt(dimensions[1]), sizes);
                if (closest != null) request.setSize(closest);
            }
            return;
        }
        var sizeField = modelConfig.getResolvedDefinition().getParameters().stream()
                .filter(field -> "size".equals(field.getName()))
                .findFirst()
                .orElse(null);
        if (sizeField != null
                && sizeField.getChoices() != null
                && !sizeField.getChoices().isEmpty()) {
            if (sizeField.getChoices().stream().anyMatch(choice -> expected.equalsIgnoreCase(String.valueOf(choice))))
                request.setSize(expected);
            return;
        }
        if (capability != null && capability.path("allowCustomWH").asBoolean(false)) request.setSize(expected);
    }

    private static void normalizeWholeImageEditSize(
            MediaImageGenerateRequest request, AiModelConfigVo modelConfig, boolean verifyMetadata) {
        if (!isCanvasWholeImageEdit(request) || modelConfig == null) return;
        String requested = request.getSize();
        if (StringUtils.isNotBlank(requested)
                && !requested.equalsIgnoreCase(StringUtils.defaultString(modelConfig.getDefaultSizeCode()))) return;
        var source = verifyMetadata
                ? cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.verifiedDimensions(
                        request, "原图")
                : cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.authorizedDimensions(
                        request, false, "原图");
        String closest = closestImageSize(
                source.width(),
                source.height(),
                ModelCapabilityResolver.readImageSceneOptions(
                        modelConfig, "imageEdit", ModelCapabilityResolver.KEY_SIZE_OPTIONS));
        if (closest != null) request.setSize(closest);
    }

    static String closestImageSize(int sourceWidth, int sourceHeight, java.util.List<String> sizes) {
        if (sourceWidth <= 0 || sourceHeight <= 0 || sizes == null) return null;
        double sourceRatio = sourceWidth / (double) sourceHeight;
        double sourcePixels = (double) sourceWidth * sourceHeight;
        String closest = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (String size : sizes) {
            String normalized = normalizeImageDimensions(size);
            if (normalized == null) continue;
            String[] parts = normalized.split("x");
            double width = Double.parseDouble(parts[0]);
            double height = Double.parseDouble(parts[1]);
            double ratioError = Math.abs(Math.log((width / height) / sourceRatio));
            double areaError = Math.abs(Math.log((width * height) / sourcePixels));
            double score = ratioError * 10D + areaError;
            if (score < bestScore) {
                bestScore = score;
                closest = normalized;
            }
        }
        return closest;
    }

    private static String normalizeImageDimensions(String value) {
        if (StringUtils.isBlank(value)) return null;
        String[] parts = value.trim().split("[*xX×]");
        if (parts.length != 2) return null;
        try {
            int width = Integer.parseInt(parts[0].trim());
            int height = Integer.parseInt(parts[1].trim());
            return width > 0 && height > 0 ? width + "x" + height : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static boolean matchesImageRatio(int width, int height, String value) {
        String[] parts = StringUtils.defaultString(value).trim().split("[:/]");
        if (parts.length != 2) return false;
        try {
            double expected = Double.parseDouble(parts[0].trim()) / Double.parseDouble(parts[1].trim());
            return expected > 0 && Math.abs(width / (double) height - expected) < 0.000001d;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private MediaImageGenerateRequest protectedImageEditRequest(RightHandMediaTask task) {
        if (task == null
                || !MediaType.IMAGE.name().equals(task.getMediaType())
                || StringUtils.isBlank(task.getRequestJson())) {
            return null;
        }
        MediaImageGenerateRequest request = JSONUtil.toBean(task.getRequestJson(), MediaImageGenerateRequest.class);
        if (!cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.requiresResultProtection(request)
                && !isLayerDecomposition(request)
                && !isCanvasWholeImageEdit(request)) {
            return null;
        }
        if (!isLayerDecomposition(request)) modelResourceUrlSigner.sign(request);
        return request;
    }

    private static boolean isLayerDecomposition(MediaImageGenerateRequest request) {
        return request != null && "image_layer_decomposition".equals(request.getCapabilityCode());
    }

    private static boolean isCanvasWholeImageEdit(MediaImageGenerateRequest request) {
        return request != null
                && "image_edit".equals(request.getCapabilityCode())
                && Set.of(
                                "canvas.image.relight",
                                "canvas.image.multi_view",
                                "canvas.image.touch_edit",
                                "canvas.image.emotion",
                                "canvas.image.portrait_texture",
                                "canvas.image.style_apply")
                        .contains(request.getBusinessFuncCode());
    }

    private static final class LayerOutputInvalidException extends RuntimeException {
        private LayerOutputInvalidException(String message) {
            super(message);
        }
    }

    private void validateLayerManifestBeforeSettlement(RightHandMediaTask task) {
        List<RightHandMediaResult> results = selectOrderedTaskResults(task.getId());
        if (results.isEmpty())
            throw new LayerOutputInvalidException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.44"));
        for (RightHandMediaResult result : results) {
            if (StringUtils.isBlank(result.getOriginUrl())) {
                throw new LayerOutputInvalidException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.45"));
            }
            byte[] bytes;
            try {
                bytes = downloadOriginBytesWithRetry(task, result.getOriginUrl());
            } catch (RuntimeException unavailable) {
                log.warn(
                        Messages.get(
                                "log.application_core.media.service.impl.media_generation_service_impl.116",
                                task.getId(),
                                result.getResultIndex()),
                        unavailable);
                throw new LayerOutputInvalidException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.46"));
            }
            validateLayerImageBytes(result, bytes);
        }
    }

    private void validateLayerImageBytes(RightHandMediaResult result, byte[] generated) {
        if (generated.length > 50L * 1024 * 1024) {
            throw new LayerOutputInvalidException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.47"));
        }
        if (generated.length < 8
                || generated[0] != (byte) 0x89
                || generated[1] != 'P'
                || generated[2] != 'N'
                || generated[3] != 'G') {
            throw new LayerOutputInvalidException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.48"));
        }
        java.awt.image.BufferedImage image;
        try (javax.imageio.stream.ImageInputStream input =
                javax.imageio.ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(generated))) {
            java.util.Iterator<javax.imageio.ImageReader> readers = javax.imageio.ImageIO.getImageReaders(input);
            if (!readers.hasNext())
                throw new LayerOutputInvalidException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.49"));
            javax.imageio.ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > 20_000_000L) {
                    throw new LayerOutputInvalidException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.50"));
                }
                image = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (java.io.IOException invalid) {
            throw new LayerOutputInvalidException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.49"));
        }
        if (image == null
                || (result.getResultIndex() != null
                        && result.getResultIndex() > 0
                        && !image.getColorModel().hasAlpha())) {
            throw new LayerOutputInvalidException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.51"));
        }
        com.alibaba.fastjson2.JSONObject metadata = result.getMetadataJson() == null
                ? null
                : com.alibaba.fastjson2.JSON.parseObject(result.getMetadataJson());
        if (metadata == null
                || image.getWidth() != metadata.getIntValue("width")
                || image.getHeight() != metadata.getIntValue("height")) {
            throw new LayerOutputInvalidException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.52"));
        }
    }

    private void persistProtectedImageResults(RightHandMediaTask task, MediaImageGenerateRequest request) {
        org.redisson.api.RLock lock = redissonClient == null
                ? null
                : redissonClient.getLock("right-hand:media:image-edit:persist:" + task.getId());
        boolean locked = lock == null;
        try {
            if (lock != null) {
                locked = lock.tryLock();
                if (!locked) return;
            }
            persistProtectedImageResultsLocked(task, request);
        } finally {
            if (lock != null && locked && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private void persistProtectedImageResultsLocked(RightHandMediaTask task, MediaImageGenerateRequest request) {
        List<RightHandMediaResult> results = selectOrderedTaskResults(task.getId());
        if (results.isEmpty()) {
            String operator = task.getUserId() == null ? "" : String.valueOf(task.getUserId());
            rightHandMediaResultMapper.upsertTaskResult(
                    task.getId(), 0, task.getMediaType(), task.getOriginUrl(), operator);
            results = selectOrderedTaskResults(task.getId());
        }
        if (results.isEmpty())
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.53"));

        boolean layerDecomposition = isLayerDecomposition(request);
        boolean wholeImageEdit = isCanvasWholeImageEdit(request);
        cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.PreparedProtection protection =
                layerDecomposition || wholeImageEdit
                        ? null
                        : cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport
                                .prepareResultProtection(request);
        java.awt.image.BufferedImage sourceImage = wholeImageEdit
                ? cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.verifiedSourceImage(request)
                : null;
        for (RightHandMediaResult result : results) {
            if (StringUtils.isNotBlank(result.getOssUrl())) continue;
            if (StringUtils.isBlank(result.getOriginUrl()))
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.54"));
            byte[] generated = downloadOriginBytesWithRetry(task, result.getOriginUrl());
            byte[] protectedBytes = layerDecomposition
                    ? generated
                    : wholeImageEdit
                            ? cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport
                                    .fitWholeImageResult(sourceImage, generated)
                            : cn.tolim.righthand.application.core.media.provider.ImageEditAssetSupport.protectResult(
                                    protection, generated);
            if (layerDecomposition) {
                validateLayerImageBytes(result, generated);
            }
            UploadResult upload;
            try {
                upload = OssFactory.instance().uploadSuffix(protectedBytes, ".png", "image/png");
            } catch (java.io.IOException ex) {
                log.warn(
                        Messages.get(
                                "log.application_core.media.service.impl.media_generation_service_impl.117",
                                task.getId(),
                                result.getResultIndex()),
                        ex);
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.55"));
            }
            LambdaUpdateWrapper<RightHandMediaResult> update = new LambdaUpdateWrapper<>();
            update.eq(RightHandMediaResult::getId, result.getId());
            update.isNull(RightHandMediaResult::getOssUrl);
            update.set(RightHandMediaResult::getOssUrl, upload.getUrl());
            update.set(RightHandMediaResult::getMimeType, "image/png");
            update.set(RightHandMediaResult::getFileSize, (long) protectedBytes.length);
            update.set(
                    RightHandMediaResult::getUpdateBy,
                    task.getUserId() == null ? "" : String.valueOf(task.getUserId()));
            update.set(RightHandMediaResult::getUpdateTime, new Date());
            rightHandMediaResultMapper.update(null, update);
        }

        results = selectOrderedTaskResults(task.getId());
        if (results.isEmpty() || results.stream().anyMatch(value -> StringUtils.isBlank(value.getOssUrl()))) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.56"));
        }
        task.setOssUrl(results.get(0).getOssUrl());
        task.setErrorMessage(null);
    }

    private void persistOrderedImageResults(RightHandMediaTask task) {
        org.redisson.api.RLock lock = redissonClient == null
                ? null
                : redissonClient.getLock("right-hand:media:image-results:persist:" + task.getId());
        boolean locked = lock == null;
        try {
            if (lock != null) {
                locked = lock.tryLock();
                if (!locked) return;
            }
            List<RightHandMediaResult> results = selectOrderedTaskResults(task.getId());
            for (RightHandMediaResult result : results) {
                if (StringUtils.isNotBlank(result.getOssUrl())) continue;
                if (StringUtils.isBlank(result.getOriginUrl()))
                    throw new ServiceException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.20"));
                byte[] bytes = downloadOriginBytesWithRetry(task, result.getOriginUrl());
                String suffix = detectSuffix(result.getOriginUrl(), task);
                String contentType = resolveContentType(task, suffix);
                UploadResult upload;
                try {
                    upload = OssFactory.instance().uploadSuffix(bytes, suffix, contentType);
                } catch (java.io.IOException ex) {
                    throw new ServiceException(
                            Messages.get("error.application_core.media.service.impl.media_generation_service_impl.57"));
                }
                LambdaUpdateWrapper<RightHandMediaResult> update = new LambdaUpdateWrapper<>();
                update.eq(RightHandMediaResult::getId, result.getId());
                update.isNull(RightHandMediaResult::getOssUrl);
                update.set(RightHandMediaResult::getOssUrl, upload.getUrl());
                update.set(RightHandMediaResult::getMimeType, contentType);
                update.set(RightHandMediaResult::getFileSize, (long) bytes.length);
                update.set(
                        RightHandMediaResult::getUpdateBy,
                        task.getUserId() == null ? "" : String.valueOf(task.getUserId()));
                update.set(RightHandMediaResult::getUpdateTime, new Date());
                rightHandMediaResultMapper.update(null, update);
            }
            results = selectOrderedTaskResults(task.getId());
            if (results.isEmpty() || results.stream().anyMatch(value -> StringUtils.isBlank(value.getOssUrl()))) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.impl.media_generation_service_impl.58"));
            }
            task.setOssUrl(results.get(0).getOssUrl());
            task.setErrorMessage(null);
        } finally {
            if (lock != null && locked && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private List<RightHandMediaResult> selectOrderedTaskResults(Long taskId) {
        return rightHandMediaResultMapper.selectList(new LambdaQueryWrapper<RightHandMediaResult>()
                .eq(RightHandMediaResult::getTaskId, taskId)
                .orderByAsc(RightHandMediaResult::getResultIndex, RightHandMediaResult::getId));
    }

    @Override
    public List<MediaTaskListItem> listUserTasks(MediaTaskListRequest request, Long userId) {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RightHandMediaTask::getUserId, userId);

        if (request != null && request.getProjectId() != null) {
            wrapper.eq(RightHandMediaTask::getProjectId, request.getProjectId());
        }
        if (request != null && request.getEpisodeId() != null) {
            wrapper.eq(RightHandMediaTask::getEpisodeId, request.getEpisodeId());
        }
        if (request != null && cn.hutool.core.util.StrUtil.isNotBlank(request.getMediaType())) {
            wrapper.eq(RightHandMediaTask::getMediaType, request.getMediaType());
        }
        if (request != null && cn.hutool.core.util.StrUtil.isNotBlank(request.getStatus())) {
            wrapper.eq(RightHandMediaTask::getStatus, request.getStatus());
        }

        wrapper.orderByDesc(RightHandMediaTask::getCreateTime);

        wrapper.select(
                RightHandMediaTask::getId,
                RightHandMediaTask::getProjectId,
                RightHandMediaTask::getEpisodeId,
                RightHandMediaTask::getMediaType,
                RightHandMediaTask::getProtocol,
                RightHandMediaTask::getModelName,
                RightHandMediaTask::getPrompt,
                RightHandMediaTask::getStatus,
                RightHandMediaTask::getOssUrl,
                RightHandMediaTask::getResultText,
                RightHandMediaTask::getErrorMessage,
                RightHandMediaTask::getErrorDetailJson,
                RightHandMediaTask::getBillingStatus,
                RightHandMediaTask::getFrozenAmount,
                RightHandMediaTask::getActualCost,
                RightHandMediaTask::getCreateTime,
                RightHandMediaTask::getUpdateTime);

        List<RightHandMediaTask> tasks = rightHandMediaTaskMapper.selectList(wrapper);

        return tasks.stream().map(this::toListItem).toList();
    }

    private MediaTaskListItem toListItem(RightHandMediaTask task) {
        String promptSummary = task.getPrompt();
        if (promptSummary != null && promptSummary.length() > 200) {
            promptSummary = promptSummary.substring(0, 200);
        }
        String errorCode = null;
        String errorType = null;
        String errorSource = null;
        Boolean retryable = null;
        String userMessage = task.getErrorMessage();
        if (StringUtils.isNotBlank(task.getErrorMessage()) || StringUtils.isNotBlank(task.getErrorDetailJson())) {
            TaskErrorResult normalized = TaskErrorSnapshot.fromTask(task);
            errorCode = normalized.getErrorCode();
            errorType = normalized.getErrorType();
            errorSource = normalized.getErrorSource();
            retryable = normalized.isRetryable();
            userMessage = normalized.getUserMessage();
        }
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        return MediaTaskListItem.builder()
                .taskId(task.getId())
                .projectId(task.getProjectId())
                .episodeId(task.getEpisodeId())
                .mediaType(task.getMediaType())
                .protocol(task.getProtocol())
                .modelName(task.getModelName())
                .prompt(promptSummary)
                .status(task.getStatus())
                .ossUrl(task.getOssUrl())
                .textContent(task.getResultText())
                .errorMessage(userMessage)
                .errorCode(errorCode)
                .errorType(errorType)
                .errorSource(errorSource)
                .retryable(retryable)
                .billingStatus(task.getBillingStatus())
                .refundStatus(RefundStatusMapper.resolveWithFrozen(
                        task.getStatus(),
                        task.getBillingStatus(),
                        task.getFrozenAmount() != null && task.getFrozenAmount().signum() > 0))
                .actualCost(task.getActualCost())
                .createTime(task.getCreateTime() != null ? sdf.format(task.getCreateTime()) : null)
                .settlementUsageSource(settlementUsageSource(task))
                .updateTime(task.getUpdateTime() != null ? sdf.format(task.getUpdateTime()) : null)
                .build();
    }

    private static Long sumTokensSafely(Object inputLike, Object outputLike) {
        Long a = toLongOrNull(inputLike);
        Long b = toLongOrNull(outputLike);
        if (a == null && b == null) {
            return null;
        }
        return (a == null ? 0L : a) + (b == null ? 0L : b);
    }

    private static Long toLongOrNull(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(v.toString().trim());
        } catch (Exception e) {
            return null;
        }
    }
}

package cn.tolim.righthand.application.core.storyboard.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.AgentDefaultParamsApplier;
import cn.tolim.righthand.application.core.agent.AgentModelDefault;
import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;
import cn.tolim.righthand.application.core.media.provider.ReferenceImageLimiter;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuotePreparer;
import cn.tolim.righthand.application.core.media.service.MediaTaskArchiveService;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskExecutionRejectedException;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLogicalType;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.queue.MediaGenFanInSupport;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IRpsFormImageBusinessService.ReferenceEnablePlan;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageReference;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardImageGenerationService;
import cn.tolim.righthand.application.core.storyboard.support.StoryboardImageBindings;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class StoryboardImageGenerationServiceImpl implements IStoryboardImageGenerationService {
    private static final String DEFAULT_AGENT_CODE = "right_hand_storyboard_image";

    private static final String BIZ_CATEGORY = "main_storyboard_image";

    private static final String TASK_TYPE_STORYBOARD_IMAGE_GENERATE = "storyboard_image_generate";

    private static final String BIZ_TASK_TYPE = "storyboard_image_generate";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_QUEUED = "QUEUED";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";

    private static final String MODEL_TYPE_IMAGE = "image";

    private static final String DEL_FLAG_NORMAL = "0";

    private static final int SELECTED_NO = 0;
    private static final int SELECTED_YES = 1;

    private static final String GEN_TYPE_IMAGE = "image";

    private static final int MAX_PROMPT_LENGTH = 8000;

    private static final int MAX_USER_INPUT_LENGTH = 500;

    private static final int MAX_NEGATIVE_PROMPT_LENGTH = 1000;

    private static final int MIN_COUNT = 1;
    private static final int MAX_COUNT = 8;

    private static final int MAX_BATCH_SHOTS = 20;

    private static final int MAX_RUN_NO = 999;

    private static final int MAX_REFERENCE_IMAGES = 8;

    private static final Pattern REF_PATTERN = Pattern.compile("@图片(\\d+)\\[([^\\]]+)\\]");

    private static final String REFERENCE_MAPPING_HEADER = "\n---参考图映射---\n";

    private static final String FORM_LOCK_PREFIX = "asset:form:lock:";

    private static final long FORM_LOCK_TTL_SECONDS = 30L * 60L;

    private static final long LOCK_INFLIGHT_GRACE_MS = 120_000L;

    private static final Set<String> IMAGE_IN_PROGRESS_STATUSES =
            Set.of("INIT", "PENDING", "QUEUED", "PROCESSING", "WAIT_POLL", "WAIT_CALLBACK");

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final org.springframework.data.redis.core.script.DefaultRedisScript<Long> SHOT_LOCK_RELEASE_SCRIPT =
            new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
                    Long.class);

    private static final org.springframework.data.redis.core.script.DefaultRedisScript<Long> SHOT_LOCK_RENEW_SCRIPT =
            new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                    "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('expire', KEYS[1], "
                            + FORM_LOCK_TTL_SECONDS + ") else return 0 end",
                    Long.class);

    private static final class ShotLock {
        final String key;
        final String token;

        ShotLock(String key, String token) {
            this.key = key;
            this.token = token;
        }
    }

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private IMediaGenerationService mediaGenerationService;

    @Autowired
    private MediaBillingQuotePreparer mediaBillingQuotePreparer;

    @Autowired
    private BillingPreHoldCalculationService billingPreHoldCalculationService;

    @Autowired
    private BillingQuoteAssembler billingQuoteAssembler;

    @Autowired
    private MediaTaskArchiveService mediaTaskArchiveService;

    @Autowired
    private StoryboardImageReferenceResolver storyboardImageReferenceResolver;

    @Autowired
    private StoryboardImageBindings storyboardImageBindings;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private cn.tolim.righthand.application.core.rps.service.IRpsFormImageBusinessService rpsFormImageBusinessService;

    @Autowired
    private AgentDefaultParamsApplier agentDefaultParamsApplier;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private BatchTaskSlotService batchTaskSlotService;

    @Autowired
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskQueueService taskQueueService;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Override
    public StoryboardImageGenerateVO generateImage(StoryboardImageGenerateRequest request, Long userId) {
        return generateImage(request, userId, false);
    }

    @Override
    public StoryboardImageGenerateVO generateImage(
            StoryboardImageGenerateRequest request, Long userId, boolean batchMode) {
        return generateImage(request, userId, batchMode, null);
    }

    @Override
    public StoryboardImageGenerateVO generateImage(
            StoryboardImageGenerateRequest request,
            Long userId,
            boolean batchMode,
            BatchTaskSlotReservation slotReservation) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequest(request);
        boolean single = ids.size() == 1;
        int perShotCount = single ? clampCount(request.getCount()) : 1;

        String effectiveAgentCode = StrUtil.blankToDefault(request.getAgentCode(), DEFAULT_AGENT_CODE);
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.1",
                userId,
                ids.size(),
                single,
                perShotCount,
                effectiveAgentCode,
                request.getModelName(),
                StrUtil.isNotBlank(request.getImagePrompt())));

        RightHandAgent agent = loadAndAssertAgent(effectiveAgentCode);
        AiModelConfigVo modelConfig = resolveModelConfig(
                request.getModelName(),
                agent,
                single && CollectionUtil.isNotEmpty(request.getImageReferences())
                        ? "image_to_image"
                        : resolveImageCapability(ids, single ? request.getImagePrompt() : null, userId));
        String modelCode = modelConfig.getModelCode();
        Long modelId = modelConfig.getId();

        ModelCapabilityResolver.ImageSizeSpec sizeSpec = resolveImageSizeSpec(modelConfig, request, ids, userId);
        String resolvedSize = sizeSpec.size();
        String resolvedAspectRatio = sizeSpec.aspectRatio();

        final boolean singleFinal = single;
        final int perShotCountFinal = perShotCount;
        boolean batchWorkflow = batchMode || !single;
        return submitBatch(
                userId,
                ids,
                single,
                perShotCount,
                batchWorkflow,
                batchWorkflow,
                effectiveAgentCode,
                modelCode,
                modelId,
                modelConfig,
                resolvedAspectRatio,
                resolvedSize,
                request.getNegativePrompt(),
                request.getUserInputText(),
                slotReservation,
                sb -> prepareShot(
                        sb,
                        singleFinal,
                        request.getImagePrompt(),
                        request.getUserInputText(),
                        userId,
                        perShotCountFinal,
                        modelConfig,
                        true,
                        request.getImageReferences()));
    }

    @Override
    public BillingQuoteVO quoteImage(StoryboardImageGenerateRequest request, Long userId) {
        return quoteImageInternal(request, userId, false);
    }

    @Override
    public BillingQuoteVO quotePlannedImage(StoryboardImageGenerateRequest request, Long userId) {
        return quoteImageInternal(request, userId, true);
    }

    private BillingQuoteVO quoteImageInternal(
            StoryboardImageGenerateRequest request, Long userId, boolean plannedPrompt) {
        validateUserId(userId);
        List<Long> ids = validateBatchRequest(request);
        boolean single = ids.size() == 1;
        int perShotCount = single ? clampCount(request.getCount()) : 1;
        RightHandAgent agent = loadAndAssertAgent(StrUtil.blankToDefault(request.getAgentCode(), DEFAULT_AGENT_CODE));
        AiModelConfigVo modelConfig = resolveModelConfig(
                request.getModelName(),
                agent,
                single && CollectionUtil.isNotEmpty(request.getImageReferences())
                        ? "image_to_image"
                        : resolveImageCapability(ids, single ? request.getImagePrompt() : null, userId));
        ModelCapabilityResolver.ImageSizeSpec sizeSpec = resolveImageSizeSpec(modelConfig, request, ids, userId);

        List<BillingQuoteVO> items = new ArrayList<>();
        for (Long id : ids) {
            RightHandStoryboard storyboard = loadAndCheckStoryboard(id, userId);
            PreparedShot shot = plannedPrompt
                    ? null
                    : prepareShot(
                            storyboard,
                            single,
                            request.getImagePrompt(),
                            request.getUserInputText(),
                            userId,
                            perShotCount,
                            modelConfig,
                            false,
                            request.getImageReferences());
            MediaImageGenerateRequest media = buildImageMediaRequest(
                    storyboard,
                    plannedPrompt ? null : shot.finalPrompt,
                    plannedPrompt ? List.of() : shot.referenceImages,
                    plannedPrompt ? null : shot.referenceManifestJson,
                    modelConfig,
                    userId,
                    sizeSpec.size(),
                    sizeSpec.aspectRatio(),
                    request.getNegativePrompt(),
                    Map.of());
            PreparedMediaBillingInput prepared = plannedPrompt
                    ? mediaBillingQuotePreparer.preparePlannedImageBilling(media)
                    : mediaBillingQuotePreparer.prepareImageBilling(media);
            BillingCalcResult result =
                    billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
            if (result == null || !result.isMatched()) {
                throw new ServiceException(
                        result == null
                                ? Messages.get(
                                        "error.application_core.billing.service.impl.billing_facade_service_impl.4")
                                : result.getErrorMessage());
            }
            BillingQuoteVO item =
                    billingQuoteAssembler.single("STORYBOARD_IMAGE", prepared.modelConfig(), result, perShotCount);
            items.add(plannedPrompt ? billingQuoteAssembler.asEstimated(item) : item);
        }
        return billingQuoteAssembler.aggregate("STORYBOARD_IMAGE", items);
    }

    private void validateUserId(Long userId) {
        if (Objects.isNull(userId) || userId <= 0) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.2", userId));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.1"));
        }
    }

    private List<Long> validateBatchRequest(StoryboardImageGenerateRequest request) {
        if (Objects.isNull(request)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.3"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        List<Long> ids = distinctValidIds(request.getStoryboardIds());
        boolean single = ids.size() == 1;
        validateCountRule(single, request.getCount());
        if (single
                && StrUtil.isNotBlank(request.getImagePrompt())
                && request.getImagePrompt().length() > MAX_PROMPT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.4",
                    request.getImagePrompt().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        if (StrUtil.isNotBlank(request.getNegativePrompt())
                && request.getNegativePrompt().length() > MAX_NEGATIVE_PROMPT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.5",
                    request.getNegativePrompt().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        if (StrUtil.isNotBlank(request.getUserInputText())
                && request.getUserInputText().length() > MAX_USER_INPUT_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.6",
                    request.getUserInputText().length()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.10"));
        }
        return ids;
    }

    private ModelCapabilityResolver.ImageSizeSpec resolveImageSizeSpec(
            AiModelConfigVo model, StoryboardImageGenerateRequest request, List<Long> ids, Long userId) {
        String size = request.getSize();
        if (ModelCapabilityResolver.isExplicitPixelSize(size)
                && !"tokendance".equalsIgnoreCase(model.getProviderCode())) {
            return ModelCapabilityResolver.resolveImageSpec(model, size, null);
        }
        String ratio = request.getAspectRatio();
        if (StrUtil.isBlank(ratio) && !Boolean.FALSE.equals(model.getSupportsAspectRatio())) {
            RightHandStoryboard first = rightHandStoryboardService
                    .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                            .select(RightHandStoryboard::getProjectId)
                            .in(RightHandStoryboard::getId, ids)
                            .eq(RightHandStoryboard::getUserId, userId)
                            .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByAsc(RightHandStoryboard::getId)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (first != null) {
                RightHandComicProject project = rightHandComicProjectService
                        .list(Wrappers.<RightHandComicProject>lambdaQuery()
                                .select(RightHandComicProject::getAspectRatio)
                                .eq(RightHandComicProject::getId, first.getProjectId())
                                .eq(RightHandComicProject::getUserId, userId)
                                .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                                .last("limit 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (project != null) {
                    ratio = project.getAspectRatio();
                }
            }
        }
        return ModelCapabilityResolver.resolveImageSpec(model, size, ratio);
    }

    private List<Long> distinctValidIds(List<Long> rawIds) {
        if (CollectionUtil.isEmpty(rawIds)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.7"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        List<Long> ids = new ArrayList<>();
        for (Long id : rawIds) {
            if (Objects.nonNull(id) && id > 0 && !ids.contains(id)) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.8",
                    rawIds.size()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (ids.size() > MAX_BATCH_SHOTS) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.9",
                    ids.size(),
                    MAX_BATCH_SHOTS));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.14"));
        }
        return ids;
    }

    private void validateCountRule(boolean single, Integer count) {
        if (Objects.isNull(count)) {
            return;
        }
        if (!single) {
            if (count > MIN_COUNT) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.10",
                        count));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.1"));
            }
            return;
        }
        if (count < MIN_COUNT || count > MAX_COUNT) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.11", count));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
    }

    private int clampCount(Integer count) {
        if (Objects.isNull(count)) {
            return MIN_COUNT;
        }
        if (count < MIN_COUNT || count > MAX_COUNT) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.12",
                    MIN_COUNT,
                    MAX_COUNT,
                    count));
            throw new ServiceException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.7"));
        }
        return count;
    }

    private String shortReason(String message) {
        String safe = StrUtil.blankToDefault(
                message,
                Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
        return StrUtil.sub(safe, 0, 12);
    }

    private RightHandStoryboard loadAndCheckStoryboard(Long storyboardId, Long userId) {
        RightHandStoryboard storyboard = rightHandStoryboardService
                .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getProjectId,
                                RightHandStoryboard::getEpisodeId,
                                RightHandStoryboard::getUserId,
                                RightHandStoryboard::getImagePrompt,
                                RightHandStoryboard::getScriptImageReferences,
                                RightHandStoryboard::getImagePromptReferences,
                                RightHandStoryboard::getUpdateTime,
                                RightHandStoryboard::getStoryScript,
                                RightHandStoryboard::getDelFlag)
                        .eq(RightHandStoryboard::getId, storyboardId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(storyboard) || !DEL_FLAG_NORMAL.equals(storyboard.getDelFlag())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.13",
                    storyboardId,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        if (!Objects.equals(userId, storyboard.getUserId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.14",
                    storyboardId,
                    storyboard.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        return storyboard;
    }

    private static final class PreparedShot {
        final RightHandStoryboard storyboard;
        final String finalPrompt;
        final String rawImagePrompt;
        String imagePromptReferences;
        final List<String> referenceImages;
        final String referenceManifestJson;
        final String userImagePromptInput;
        final int takeCount;

        PreparedShot(
                RightHandStoryboard storyboard,
                String finalPrompt,
                String rawImagePrompt,
                List<String> referenceImages,
                String referenceManifestJson,
                String userImagePromptInput,
                int takeCount) {
            this.storyboard = storyboard;
            this.finalPrompt = finalPrompt;
            this.rawImagePrompt = rawImagePrompt;
            this.referenceImages = referenceImages;
            this.referenceManifestJson = referenceManifestJson;
            this.userImagePromptInput = userImagePromptInput;
            this.takeCount = takeCount;
        }
    }

    @FunctionalInterface
    private interface ShotPreparer {
        PreparedShot prepare(RightHandStoryboard storyboard);
    }

    private PreparedShot prepareShot(
            RightHandStoryboard sb,
            boolean single,
            String inputImagePrompt,
            String userInputText,
            Long userId,
            int perShotCount,
            AiModelConfigVo modelConfig,
            boolean applyReferenceEnable) {
        return prepareShot(
                sb,
                single,
                inputImagePrompt,
                userInputText,
                userId,
                perShotCount,
                modelConfig,
                applyReferenceEnable,
                null);
    }

    private PreparedShot prepareShot(
            RightHandStoryboard sb,
            boolean single,
            String inputImagePrompt,
            String userInputText,
            Long userId,
            int perShotCount,
            AiModelConfigVo modelConfig,
            boolean applyReferenceEnable,
            List<StoryboardImageReference> submittedReferences) {
        String imagePrompt = resolveImagePrompt(single ? inputImagePrompt : null, sb);
        var bindings = single && submittedReferences != null
                ? submittedReferences
                : StoryboardImageBindings.read(sb.getImagePromptReferences());
        if (bindings == null
                || (single
                        && submittedReferences == null
                        && StrUtil.isNotBlank(inputImagePrompt)
                        && !Objects.equals(inputImagePrompt, sb.getImagePrompt()))) {
            bindings = StoryboardImageBindings.read(sb.getScriptImageReferences());
            if (bindings != null && !bindings.isEmpty()) {
                return prepareBoundShot(
                        sb, imagePrompt, inputImagePrompt, userInputText, perShotCount, modelConfig, bindings, true);
            }
        } else {
            return prepareBoundShot(
                    sb,
                    imagePrompt,
                    single ? inputImagePrompt : null,
                    userInputText,
                    perShotCount,
                    modelConfig,
                    bindings,
                    false);
        }
        Map<Integer, String> refNameByN = parseAtReferences(imagePrompt);
        List<Long> additionallyEnabledIds = List.of();
        if (CollectionUtil.isNotEmpty(refNameByN)) {
            ReferenceEnablePlan enablePlan =
                    rpsFormImageBusinessService.planReferenceEnable(sb.getProjectId(), userId, refNameByN.values());
            List<String> missingNames = enablePlan.missingNames();
            if (CollectionUtil.isNotEmpty(missingNames)) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.15",
                        sb.getId(),
                        formatMissingRefs(imagePrompt, missingNames)));
                java.util.Set<String> missingSet = missingNames.stream()
                        .map(StoryboardImageReferenceResolver::normalizeAssetRefName)
                        .collect(java.util.stream.Collectors.toSet());
                List<String> availableNames = refNameByN.values().stream()
                        .filter(name ->
                                !missingSet.contains(StoryboardImageReferenceResolver.normalizeAssetRefName(name)))
                        .collect(java.util.stream.Collectors.toList());
                if (CollectionUtil.isNotEmpty(availableNames)) {
                    enablePlan =
                            rpsFormImageBusinessService.planReferenceEnable(sb.getProjectId(), userId, availableNames);
                    List<String> unexpectedMissing = enablePlan.missingNames();
                    if (CollectionUtil.isNotEmpty(unexpectedMissing)) {
                        log.warn(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.16",
                                sb.getId(),
                                unexpectedMissing));
                    }
                }
            }
            additionallyEnabledIds = enablePlan.imageIdsToEnable();
            if (applyReferenceEnable) {
                rpsFormImageBusinessService.applyReferenceEnablePlan(enablePlan, userId);
            }
        }
        int maxReferenceImages = ReferenceImageLimiter.resolveMax(modelConfig, MAX_REFERENCE_IMAGES);
        ImagePromptResolution promptResolution =
                compactImagePrompt(imagePrompt, sb, userId, maxReferenceImages, additionallyEnabledIds);
        String effectivePrompt = promptResolution.prompt;
        StoryboardImageReferenceResolver.ResolveResult refResult = storyboardImageReferenceResolver.resolve(
                effectivePrompt, sb.getProjectId(), userId, additionallyEnabledIds);
        if (CollectionUtil.isNotEmpty(refResult.getUnresolvedNames())) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.17",
                    sb.getId(),
                    formatMissingRefs(effectivePrompt, refResult.getUnresolvedNames())));
            promptResolution =
                    compactImagePrompt(effectivePrompt, sb, userId, maxReferenceImages, additionallyEnabledIds);
            effectivePrompt = promptResolution.prompt;
            refResult = storyboardImageReferenceResolver.resolve(
                    effectivePrompt, sb.getProjectId(), userId, additionallyEnabledIds);
        }
        int minReferenceImages = ReferenceImageLimiter.readMinFromCapabilityJson(modelConfig.getCapabilityJson());
        if (refResult.getReferenceImageUrls().size() < minReferenceImages
                || (CollectionUtil.isEmpty(refResult.getReferenceImageUrls())
                        && Boolean.FALSE.equals(modelConfig.getSupportsTextInput()))) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.18",
                    sb.getId(),
                    minReferenceImages,
                    refResult.getReferenceImageUrls().size(),
                    modelConfig.getSupportsTextInput()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.2"));
        }
        String finalPrompt = buildFinalPrompt(effectivePrompt, refResult, userInputText);
        List<String> referenceImages = ReferenceImageLimiter.limit(
                refResult.getReferenceImageUrls(), modelConfig, MAX_REFERENCE_IMAGES, "分镜图生成");
        String referenceManifestJson = buildReferenceManifestJson(effectivePrompt, sb, userId, additionallyEnabledIds);
        String userImagePromptInput = single ? inputImagePrompt : null;
        return new PreparedShot(
                sb,
                finalPrompt,
                imagePrompt,
                referenceImages,
                referenceManifestJson,
                userImagePromptInput,
                perShotCount);
    }

    private PreparedShot prepareBoundShot(
            RightHandStoryboard storyboard,
            String imagePrompt,
            String submittedPrompt,
            String userInputText,
            int count,
            AiModelConfigVo model,
            List<StoryboardImageReference> references,
            boolean fromScript) {
        var plan = storyboardImageBindings.resolve(storyboard, imagePrompt, references, fromScript);
        var urls = ReferenceImageLimiter.limit(plan.urls(), model, MAX_REFERENCE_IMAGES, "分镜图生成");
        if (urls.size() < ReferenceImageLimiter.readMinFromCapabilityJson(model.getCapabilityJson())
                || (urls.isEmpty() && Boolean.FALSE.equals(model.getSupportsTextInput()))) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.2"));
        }
        StoryboardImageReferenceResolver.ResolveResult resolved = new StoryboardImageReferenceResolver.ResolveResult();
        resolved.setReferenceImageUrls(urls);
        String manifest;
        try {
            manifest = OBJECT_MAPPER.writeValueAsString(plan.manifest());
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException(
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.3"),
                    ex);
        }
        var shot = new PreparedShot(
                storyboard,
                buildFinalPrompt(plan.prompt(), resolved, userInputText),
                plan.prompt(),
                urls,
                manifest,
                submittedPrompt,
                count);
        shot.imagePromptReferences = StoryboardImageBindings.write(plan.saved());
        return shot;
    }

    private ImagePromptResolution compactImagePrompt(
            String prompt,
            RightHandStoryboard storyboard,
            Long userId,
            int maxReferenceImages,
            List<Long> additionallyEnabledIds) {
        List<StoryboardImageReferenceResolver.ResolvedImageReference> rich =
                storyboardImageReferenceResolver.resolveRich(
                        prompt, storyboard.getProjectId(), userId, additionallyEnabledIds);
        long validReferenceCount = rich.stream()
                .filter(ref -> ref.getType() == StoryboardImageReferenceResolver.RefType.REFERENCE)
                .filter(ref -> StrUtil.isNotBlank(ref.getUrl()))
                .count();
        if (maxReferenceImages >= 0 && validReferenceCount > maxReferenceImages) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.19",
                    storyboard.getId(),
                    maxReferenceImages,
                    validReferenceCount));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.4"));
        }
        Map<Integer, Integer> compactByOriginal = new LinkedHashMap<>();
        int compact = 0;
        for (StoryboardImageReferenceResolver.ResolvedImageReference ref : rich) {
            if (ref.getType() == StoryboardImageReferenceResolver.RefType.REFERENCE
                    && StrUtil.isNotBlank(ref.getUrl())
                    && (maxReferenceImages < 0 || compact < maxReferenceImages)) {
                compactByOriginal.put(ref.getN(), ++compact);
            }
        }
        Matcher matcher = REF_PATTERN.matcher(StrUtil.nullToEmpty(prompt));
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            int originalN;
            try {
                originalN = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException e) {
                matcher.appendReplacement(rewritten, Matcher.quoteReplacement(matcher.group()));
                continue;
            }
            Integer compactN = compactByOriginal.get(originalN);
            String name = StrUtil.trimToEmpty(matcher.group(2));
            String replacement = Objects.nonNull(compactN) ? "@图片" + compactN + "[" + name + "]" : name;
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        return new ImagePromptResolution(rewritten.toString());
    }

    private static final class ImagePromptResolution {
        final String prompt;

        ImagePromptResolution(String prompt) {
            this.prompt = prompt;
        }
    }

    private String resolveImagePrompt(String inputPrompt, RightHandStoryboard storyboard) {
        if (StrUtil.isNotBlank(inputPrompt)) {
            return inputPrompt;
        }
        String dbPrompt = storyboard.getImagePrompt();
        if (StrUtil.isBlank(dbPrompt)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.20",
                    storyboard.getId(),
                    storyboard.getUserId()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_EMPTY,
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.7"));
        }
        return dbPrompt;
    }

    private RightHandAgent loadAndAssertAgent(String agentCode) {
        RightHandAgent agent;
        try {
            agent = rightHandAgentService.getByAgentCodeAndAssertBizCategory(agentCode, BIZ_CATEGORY);
        } catch (ServiceException ex) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.21",
                    agentCode,
                    BIZ_CATEGORY,
                    ex.getMessage()));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.2"));
        }
        if (Objects.isNull(agent) || !Objects.equals(1, agent.getStatus())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.22",
                    agentCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.2"));
        }
        return agent;
    }

    private AiModelConfigVo resolveModelConfig(String requestModelCode, RightHandAgent agent) {
        return resolveModelConfig(requestModelCode, agent, null);
    }

    private AiModelConfigVo resolveModelConfig(String requestModelCode, RightHandAgent agent, String capabilityCode) {
        if (Objects.isNull(agent)) {
            log.error(Messages.get("log.application_core.rps.service.impl.asset_extract_service_impl.31"));
            throw new ServiceException(Messages.get(
                    "error.application_core.projectgenconfig.service.impl.project_gen_config_resolver_impl.2"));
        }
        if (StrUtil.isNotBlank(requestModelCode)) {
            AiModelConfigVo modelConfig = StrUtil.isBlank(agent.getBizCategoryCode())
                    ? aiModelConfigService.selectByModelCode(requestModelCode)
                    : aiModelConfigService.selectForBusiness(
                            requestModelCode, agent.getBizCategoryCode(), capabilityCode);
            if (Objects.isNull(modelConfig)) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.asset_extract_service_impl.32",
                        agent.getAgentCode(),
                        requestModelCode));
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
            }
            if (!Objects.equals(MODEL_TYPE_IMAGE, modelConfig.getModelType())) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.23",
                        agent.getAgentCode(),
                        requestModelCode,
                        modelConfig.getModelType()));
                throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
            }
            assertModelInBizCategoryPool(requestModelCode, modelConfig.getId(), agent);
            return modelConfig;
        }
        String agentModelCode = agent.getModelCode();
        if (StrUtil.isBlank(agentModelCode)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.asset_extract_service_impl.35", agent.getAgentCode()));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        AiModelConfigVo modelConfig = StrUtil.isBlank(agent.getBizCategoryCode())
                ? aiModelConfigService.selectByModelCode(agentModelCode)
                : aiModelConfigService.selectForBusiness(agentModelCode, agent.getBizCategoryCode(), capabilityCode);
        if (Objects.isNull(modelConfig)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.asset_extract_service_impl.25",
                    agent.getAgentCode(),
                    agentModelCode));
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        if (!Objects.equals(MODEL_TYPE_IMAGE, modelConfig.getModelType())) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.asset_extract_service_impl.26",
                    agent.getAgentCode(),
                    agentModelCode,
                    modelConfig.getModelType()));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
        }
        assertModelInBizCategoryPool(agentModelCode, modelConfig.getId(), agent);
        return modelConfig;
    }

    private String resolveImageCapability(List<Long> storyboardIds, String singlePrompt, Long userId) {
        for (Long storyboardId : storyboardIds) {
            RightHandStoryboard storyboard = loadAndCheckStoryboard(storyboardId, userId);
            String prompt = resolveImagePrompt(storyboardIds.size() == 1 ? singlePrompt : null, storyboard);
            if (CollectionUtil.isNotEmpty(parseAtReferences(prompt))
                    || (storyboard.getImagePromptReferences() == null
                            && CollectionUtil.isNotEmpty(
                                    StoryboardImageBindings.read(storyboard.getScriptImageReferences())))) {
                return "image_to_image";
            }
        }
        return "text_to_image";
    }

    private void assertModelInBizCategoryPool(String modelCode, Long modelId, RightHandAgent agent) {
        if (Objects.isNull(agent) || StrUtil.isBlank(agent.getBizCategoryCode())) {
            return;
        }
        String funcCode = agent.getBizCategoryCode();
        List<AiModelVO> pool = aiModelBusinessService.listAvailableModelsByFuncCode(funcCode);
        if (CollectionUtil.isEmpty(pool)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.24",
                    agent.getAgentCode(),
                    funcCode,
                    modelCode));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.2"));
        }
        boolean inPool = pool.stream().anyMatch(m -> Objects.equals(modelId, m.getId()));
        if (!inPool) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.25",
                    agent.getAgentCode(),
                    funcCode,
                    modelCode,
                    pool.size()));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
        }
    }

    private String formatMissingRefs(String imagePrompt, List<String> unresolvedNames) {
        Map<Integer, String> nameByN = parseAtReferences(imagePrompt);
        Set<String> missing = new java.util.HashSet<>(unresolvedNames);
        List<Integer> ns = new ArrayList<>(nameByN.keySet());
        ns.sort(Integer::compareTo);
        StringBuilder sb = new StringBuilder();
        for (Integer n : ns) {
            String name = nameByN.get(n);
            if (missing.contains(name)) {
                if (sb.length() > 0) {
                    sb.append('、');
                }
                sb.append("图片").append(n).append('[').append(name).append(']');
            }
        }
        return sb.toString();
    }

    private String buildFinalPrompt(
            String imagePrompt, StoryboardImageReferenceResolver.ResolveResult refResult, String userInputText) {
        Map<Integer, String> nameByN = parseAtReferences(imagePrompt);
        StringBuilder sb = new StringBuilder(imagePrompt);
        if (StrUtil.isNotBlank(userInputText)) {
            sb.append('\n').append("用户补充：").append(userInputText);
        }
        if (CollectionUtil.isNotEmpty(nameByN)) {
            appendReferenceMappingSection(sb, nameByN, refResult);
        }
        String finalPrompt = sb.toString();
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.26",
                finalPrompt.length(),
                nameByN.size(),
                refResult.getReferenceImageUrls().size(),
                refResult.getUnresolvedNames().size()));
        return finalPrompt;
    }

    private void appendReferenceMappingSection(
            StringBuilder sb, Map<Integer, String> nameByN, StoryboardImageReferenceResolver.ResolveResult refResult) {
        List<Integer> orderedNs = new ArrayList<>(nameByN.keySet());
        orderedNs.sort(Integer::compareTo);
        List<String> unresolvedNames = refResult.getUnresolvedNames();
        List<String> resolvedUrls = refResult.getReferenceImageUrls();
        sb.append(REFERENCE_MAPPING_HEADER);
        int resolvedCursor = 0;
        for (Integer n : orderedNs) {
            String name = nameByN.get(n);
            boolean isUnresolved = unresolvedNames.contains(name);
            if (isUnresolved) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.27",
                        n,
                        name));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.5"));
            }
            String url = (resolvedCursor < resolvedUrls.size()) ? resolvedUrls.get(resolvedCursor) : null;
            resolvedCursor++;
            if (StrUtil.isBlank(url)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.28",
                        n,
                        name));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.5"));
            }
            sb.append("【图")
                    .append(n)
                    .append("】: ")
                    .append(url)
                    .append(' ')
                    .append(name)
                    .append('\n');
        }
    }

    private Map<Integer, String> parseAtReferences(String imagePrompt) {
        Map<Integer, String> nameByN = new LinkedHashMap<>();
        if (StrUtil.isBlank(imagePrompt)) {
            return nameByN;
        }
        Matcher m = REF_PATTERN.matcher(imagePrompt);
        while (m.find()) {
            int n;
            try {
                n = Integer.parseInt(m.group(1));
            } catch (NumberFormatException e) {
                continue;
            }
            String name = StrUtil.trimToEmpty(m.group(2));
            if (StrUtil.isBlank(name)) {
                continue;
            }
            nameByN.putIfAbsent(n, name);
        }
        return nameByN;
    }

    private String buildReferenceManifestJson(
            String imagePrompt, RightHandStoryboard storyboard, Long userId, List<Long> additionallyEnabledIds) {
        try {
            List<StoryboardImageReferenceResolver.ResolvedImageReference> manifest =
                    storyboardImageReferenceResolver.resolveRich(
                            imagePrompt, storyboard.getProjectId(), userId, additionallyEnabledIds);
            if (CollectionUtil.isEmpty(manifest)) {
                return null;
            }
            return OBJECT_MAPPER.writeValueAsString(manifest);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.29",
                    storyboard.getId(),
                    e.getMessage()));
            return null;
        }
    }

    private String acquireShotLock(String lockKey, Long storyboardId) {
        String token = newLockToken();
        Boolean locked = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(lockKey, token, FORM_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        if (Boolean.TRUE.equals(locked)) {
            if (hasActiveTaskInDb(storyboardId)) {
                releaseLockIfMine(lockKey, token);
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.30",
                        storyboardId));
                return null;
            }
            return token;
        }
        if (hasActiveTaskInDb(storyboardId)) {
            return null;
        }
        Object existing = redisCache.getCacheObject(lockKey);
        long lockTs = parseLeadingTs(existing);
        if (lockTs > 0 && System.currentTimeMillis() - lockTs < LOCK_INFLIGHT_GRACE_MS) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.31",
                    storyboardId));
            return null;
        }
        log.warn(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.32", lockKey));
        releaseLockIfMine(lockKey, existing);
        String newToken = newLockToken();
        Boolean re = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(lockKey, newToken, FORM_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(re)) {
            return null;
        }
        if (hasActiveTaskInDb(storyboardId)) {
            releaseLockIfMine(lockKey, newToken);
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.33",
                    storyboardId));
            return null;
        }
        return newToken;
    }

    private String newLockToken() {
        return System.currentTimeMillis() + ":" + java.util.UUID.randomUUID();
    }

    private void releaseLockIfMine(String lockKey, Object expectedValue) {
        if (lockKey == null || expectedValue == null) {
            return;
        }
        try {
            redisCache.redisTemplate.execute(
                    SHOT_LOCK_RELEASE_SCRIPT, java.util.Collections.singletonList(lockKey), expectedValue);
        } catch (Exception ignore) {
        }
    }

    private void renewLockIfMine(String lockKey, String token) {
        if (lockKey == null || token == null) {
            return;
        }
        try {
            redisCache.redisTemplate.execute(
                    SHOT_LOCK_RENEW_SCRIPT, java.util.Collections.singletonList(lockKey), token);
        } catch (Exception ignore) {
        }
    }

    private long parseLeadingTs(Object v) {
        if (v == null) {
            return 0L;
        }
        String s = String.valueOf(v).trim();
        int idx = s.indexOf(':');
        String head = idx >= 0 ? s.substring(0, idx) : s;
        try {
            return Long.parseLong(head);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private StoryboardImageGenerateVO submitBatch(
            Long userId,
            List<Long> ids,
            boolean single,
            int perShotCount,
            boolean batchWorkflow,
            boolean overwriteExistingFinal,
            String agentCode,
            String modelCode,
            Long modelId,
            AiModelConfigVo modelConfig,
            String aspectRatio,
            String size,
            String negativePrompt,
            String userInputText,
            BatchTaskSlotReservation inheritedReservation,
            ShotPreparer preparer) {
        List<PreparedShot> prepared = new ArrayList<>();
        List<ShotLock> heldLocks = new ArrayList<>();
        List<StoryboardImageGenerateVO.ShotResult> rejected = new ArrayList<>();
        BatchTaskSlotReservation slotReservation = null;
        boolean acquiredHere = false;
        try {
            for (Long id : ids) {
                String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_IMAGE_GENERATE + ":" + id;
                ShotLock heldThis = null;
                try {
                    RightHandStoryboard sb = loadAndCheckStoryboard(id, userId);
                    String token = acquireShotLock(lockKey, id);
                    if (token == null) {
                        if (single) {
                            throw new ServiceException(Messages.get(
                                    "error.application_core.media.service.impl.media_generation_service_impl.8"));
                        }
                        rejected.add(new StoryboardImageGenerateVO.ShotResult(id, false, "任务处理中"));
                        continue;
                    }
                    heldThis = new ShotLock(lockKey, token);
                    heldLocks.add(heldThis);
                    prepared.add(preparer.prepare(sb));
                } catch (RuntimeException e) {
                    if (heldThis != null) {
                        releaseLockIfMine(heldThis.key, heldThis.token);
                        heldLocks.remove(heldThis);
                    }
                    if (single) {
                        throw e;
                    }
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.34",
                            id,
                            e.getMessage()));
                    rejected.add(new StoryboardImageGenerateVO.ShotResult(id, false, shortReason(e.getMessage())));
                }
            }
            if (prepared.isEmpty()) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.35",
                        ids,
                        rejected.size()));
                if (ids.stream().filter(Objects::nonNull).distinct().count() > 1
                        && CollectionUtil.isNotEmpty(rejected)
                        && rejected.stream().allMatch(item -> "任务处理中".equals(item.getReason()))) {
                    throw new ServiceException(
                            Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.14"));
                }
                String reason =
                        rejected.isEmpty() ? "没有可生成的分镜" : rejected.get(0).getReason();
                throw TaskErrorPresentation.toServiceException(
                        reason,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.11"));
            }
            slotReservation = resolveWorkflowSlot(prepared, inheritedReservation, batchWorkflow);
            acquiredHere = inheritedReservation == null && slotReservation != null;
            return createBatchTaskAndEnqueue(
                    userId,
                    agentCode,
                    modelCode,
                    modelId,
                    modelConfig,
                    aspectRatio,
                    size,
                    negativePrompt,
                    userInputText,
                    perShotCount,
                    overwriteExistingFinal,
                    prepared,
                    heldLocks,
                    rejected,
                    slotReservation);
        } catch (RuntimeException e) {
            for (ShotLock l : heldLocks) {
                releaseLockIfMine(l.key, l.token);
            }
            if (acquiredHere) {
                batchTaskSlotService.release(slotReservation);
            }
            throw e;
        }
    }

    private BatchTaskSlotReservation resolveWorkflowSlot(
            List<PreparedShot> prepared, BatchTaskSlotReservation inheritedReservation, boolean batchWorkflow) {
        RightHandStoryboard first = prepared.get(0).storyboard;
        boolean sameScope = prepared.stream()
                .allMatch(item -> Objects.equals(first.getProjectId(), item.storyboard.getProjectId())
                        && Objects.equals(first.getEpisodeId(), item.storyboard.getEpisodeId()));
        if (!sameScope) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.9"));
        }
        if (inheritedReservation != null) {
            if (!Objects.equals(first.getProjectId(), inheritedReservation.projectId())
                    || !Objects.equals(first.getEpisodeId(), inheritedReservation.episodeId())
                    || !inheritedReservation.logicalTypes().contains(BatchTaskLogicalType.STORYBOARD_IMAGE_WORKFLOW)) {
                throw new ServiceException(Messages.get("error.application_core.rps.queue.batch_task_slot_service.3"));
            }
            batchTaskSlotService.requireOwned(inheritedReservation);
            return inheritedReservation;
        }
        if (!batchWorkflow) {
            return null;
        }
        return batchTaskSlotService.acquireTaskSlots(
                first.getProjectId(), first.getEpisodeId(), List.of(BatchTaskLogicalType.STORYBOARD_IMAGE_WORKFLOW));
    }

    private StoryboardImageGenerateVO createBatchTaskAndEnqueue(
            Long userId,
            String agentCode,
            String modelCode,
            Long modelId,
            AiModelConfigVo modelConfig,
            String aspectRatio,
            String size,
            String negativePrompt,
            String userInputText,
            int perShotCount,
            boolean overwriteExistingFinal,
            List<PreparedShot> prepared,
            List<ShotLock> heldLocks,
            List<StoryboardImageGenerateVO.ShotResult> rejected,
            BatchTaskSlotReservation slotReservation) {
        RightHandStoryboard firstSb = prepared.get(0).storyboard;
        Long projectId = firstSb.getProjectId();
        Long episodeId = firstSb.getEpisodeId();

        int newSubtasks = 0;
        List<Long> acceptedIds = new ArrayList<>();
        List<Map<String, Object>> shotsSnapshot = new ArrayList<>();
        List<Map<String, Object>> allShotsSnapshot = new ArrayList<>();
        for (int i = 0; i < prepared.size(); i++) {
            PreparedShot ps = prepared.get(i);
            newSubtasks += ps.takeCount;
            acceptedIds.add(ps.storyboard.getId());
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("storyboardId", ps.storyboard.getId());
            s.put("takeCount", ps.takeCount);
            s.put("lockToken", heldLocks.get(i).token);
            shotsSnapshot.add(s);
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("storyboardId", ps.storyboard.getId());
            a.put("takeCount", ps.takeCount);
            a.put("finalPrompt", ps.finalPrompt);
            a.put("rawImagePrompt", ps.rawImagePrompt);
            a.put("referenceImages", ps.referenceImages);
            a.put("referenceManifestJson", ps.referenceManifestJson);
            allShotsSnapshot.add(a);
        }

        RightHandExtractTask task = new RightHandExtractTask();
        task.setProjectId(projectId);
        task.setEpisodeId(episodeId);
        task.setUserId(userId);
        task.setTaskType(TASK_TYPE_STORYBOARD_IMAGE_GENERATE);
        task.setModelCode(modelCode);
        Map<String, Object> inputMap = new LinkedHashMap<>();
        inputMap.put("storyboardIds", acceptedIds);
        inputMap.put("agentCode", agentCode);
        inputMap.put("modelCode", modelCode);
        inputMap.put("capabilityCode", modelConfig.getCapabilityCode());
        inputMap.put("aspectRatio", aspectRatio);
        inputMap.put("size", size);
        inputMap.put("negativePrompt", negativePrompt);
        inputMap.put("userInputText", userInputText);
        inputMap.put("countPerShot", perShotCount);
        inputMap.put("overwriteExistingFinal", overwriteExistingFinal);
        inputMap.put("shots", shotsSnapshot);
        inputMap.put("allShots", allShotsSnapshot);
        inputMap.put("runNo", 0);
        batchTaskSlotService.attachSnapshotMetadata(inputMap, slotReservation);
        try {
            task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.36"),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
        }
        task.setStatus(TASK_STATUS_PENDING);
        task.setTotalCount(newSubtasks);
        task.setDelFlag(DEL_FLAG_NORMAL);
        task.setCreateTime(DateUtils.getNowDate());
        task.setCreateBy(String.valueOf(userId));
        transactionTemplate.executeWithoutResult(transaction -> {
            for (PreparedShot shot : prepared) {
                if (StrUtil.isNotBlank(shot.userImagePromptInput)) saveSubmittedPrompt(shot, userId);
            }
            if (!extractTaskService.save(task))
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        });
        Long taskId = task.getId();

        boolean enqueued;
        try {
            Map<Long, Integer> shotOrdinalById = new LinkedHashMap<>();
            Map<Long, List<Integer>> takeSlotsByShot = new LinkedHashMap<>();
            for (int i = 0; i < prepared.size(); i++) {
                PreparedShot ps = prepared.get(i);
                Long sid = ps.storyboard.getId();
                shotOrdinalById.put(sid, i);
                List<Integer> slots = new ArrayList<>();
                for (int s = 0; s < ps.takeCount; s++) {
                    slots.add(s);
                }
                takeSlotsByShot.put(sid, slots);
            }
            enqueued = buildJobsAndEnqueue(
                    taskId,
                    projectId,
                    episodeId,
                    userId,
                    modelCode,
                    modelId,
                    modelConfig,
                    agentCode,
                    aspectRatio,
                    size,
                    negativePrompt,
                    userInputText,
                    perShotCount,
                    prepared,
                    heldLocks,
                    newSubtasks,
                    prepared.size(),
                    0,
                    new ArrayList<>(),
                    new ArrayList<>(),
                    new ArrayList<>(),
                    java.util.Collections.emptyMap(),
                    0,
                    false,
                    overwriteExistingFinal,
                    shotOrdinalById,
                    takeSlotsByShot);
        } catch (RuntimeException ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.37",
                            taskId),
                    ex);
            updateTaskFailed(
                    taskId,
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
            for (ShotLock l : heldLocks) {
                releaseLockIfMine(l.key, l.token);
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
        if (!enqueued) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.38",
                    taskId));
            updateTaskFailed(
                    taskId,
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.12"));
            for (ShotLock l : heldLocks) {
                releaseLockIfMine(l.key, l.token);
            }
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }

        StoryboardImageGenerateVO vo = new StoryboardImageGenerateVO();
        vo.setTaskId(taskId);
        vo.setStatus(TASK_STATUS_PENDING);
        vo.setModelName(modelCode);
        vo.setTotalShots(prepared.size());
        vo.setCountPerShot(perShotCount);
        vo.setTotalSubtasks(newSubtasks);
        List<StoryboardImageGenerateVO.ShotResult> items = new ArrayList<>();
        for (PreparedShot ps : prepared) {
            items.add(new StoryboardImageGenerateVO.ShotResult(ps.storyboard.getId(), true, null));
        }
        items.addAll(rejected);
        vo.setItems(items);
        return vo;
    }

    private void saveSubmittedPrompt(PreparedShot shot, Long userId) {
        RightHandStoryboard storyboard = shot.storyboard;
        var update = Wrappers.<RightHandStoryboard>lambdaUpdate()
                .eq(RightHandStoryboard::getId, storyboard.getId())
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                .set(RightHandStoryboard::getImagePrompt, shot.rawImagePrompt)
                .set(RightHandStoryboard::getImagePromptReferences, shot.imagePromptReferences)
                .set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate())
                .set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
        if (storyboard.getUpdateTime() == null) update.isNull(RightHandStoryboard::getUpdateTime);
        else update.eq(RightHandStoryboard::getUpdateTime, storyboard.getUpdateTime());
        if (storyboard.getStoryScript() == null) update.isNull(RightHandStoryboard::getStoryScript);
        else update.eq(RightHandStoryboard::getStoryScript, storyboard.getStoryScript());
        if (!rightHandStoryboardService.update(update))
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.6"));
    }

    private boolean buildJobsAndEnqueue(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            String modelCode,
            Long modelId,
            AiModelConfigVo modelConfig,
            String agentCode,
            String aspectRatio,
            String size,
            String negativePrompt,
            String userInputText,
            int perShotCount,
            List<PreparedShot> prepared,
            List<ShotLock> heldLocks,
            int newSubtasks,
            int totalShots,
            int seedSuccessCount,
            List<Long> seedRecordIds,
            List<Map<String, Object>> seedItems,
            List<Map<String, Object>> seedShotResults,
            Map<Long, Map<String, Object>> seedShotPrior,
            int runNo,
            boolean forcePartial,
            boolean overwriteExistingFinal,
            Map<Long, Integer> shotOrdinalById,
            Map<Long, List<Integer>> takeSlotsByShot) {
        fanInSupport.cleanup(taskId);
        List<ImageGenJob> shotJobs = new ArrayList<>();
        for (int i = 0; i < prepared.size(); i++) {
            PreparedShot ps = prepared.get(i);
            ShotLock lock = heldLocks.get(i);
            Long sid = ps.storyboard.getId();
            int ordinal = (shotOrdinalById != null && shotOrdinalById.get(sid) != null) ? shotOrdinalById.get(sid) : i;
            long bizSeqBase;
            try {
                bizSeqBase = Math.addExact(
                        Math.multiplyExact(taskId, MediaGenFanInSupport.BIZ_SEQ_PARENT_FACTOR), (long) ordinal * 1000L);
            } catch (ArithmeticException overflow) {
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.39",
                                taskId,
                                ordinal),
                        overflow);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }
            List<Integer> takeSlots = (takeSlotsByShot != null) ? takeSlotsByShot.get(sid) : null;
            if (CollectionUtil.isEmpty(takeSlots)) {
                takeSlots = new ArrayList<>();
                for (int s = 0; s < ps.takeCount; s++) {
                    takeSlots.add(s);
                }
            }
            shotJobs.add(new ImageGenJob(
                    taskId,
                    userId,
                    ps.storyboard,
                    modelCode,
                    modelId,
                    modelConfig,
                    ps.finalPrompt,
                    ps.rawImagePrompt,
                    ps.referenceImages,
                    ps.referenceManifestJson,
                    ps.takeCount,
                    aspectRatio,
                    size,
                    negativePrompt,
                    userInputText,
                    ps.userImagePromptInput,
                    agentCode,
                    bizSeqBase,
                    takeSlots,
                    lock.key,
                    lock.token,
                    overwriteExistingFinal));
        }
        ImageBatchJob batchJob = new ImageBatchJob(
                taskId,
                userId,
                modelCode,
                perShotCount,
                totalShots,
                seedSuccessCount + newSubtasks,
                seedSuccessCount,
                runNo,
                shotJobs,
                new ArrayList<>(heldLocks),
                seedRecordIds,
                seedItems,
                seedShotResults,
                seedShotPrior,
                forcePartial);
        return taskQueueService.submitLocalTask(
                taskId,
                projectId,
                episodeId,
                userId,
                modelCode,
                TASK_TYPE_STORYBOARD_IMAGE_GENERATE,
                () -> runAsyncBatch(batchJob));
    }

    private Map<String, Object> buildShotResultEntry(
            ImageBatchJob batch,
            ImageGenJob shot,
            List<Long> shotRecordIds,
            int shotSuccess,
            List<Integer> failedTakes) {
        Long sid = shot.storyboard.getId();
        Map<String, Object> prior = batch.seedShotPrior.get(sid);
        int origTakeCount = shot.imageCount;
        int baseSuccess = 0;
        List<Long> mergedRecordIds = new ArrayList<>();
        if (prior != null) {
            if (prior.get("takeCount") instanceof Number n) {
                origTakeCount = n.intValue();
            }
            if (prior.get("successCount") instanceof Number n) {
                baseSuccess = n.intValue();
            }
            if (prior.get("recordIds") instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Number n) {
                        mergedRecordIds.add(n.longValue());
                    }
                }
            }
        }
        mergedRecordIds.addAll(shotRecordIds);
        Map<String, Object> sr = new LinkedHashMap<>();
        sr.put("storyboardId", sid);
        sr.put("takeCount", origTakeCount);
        sr.put("successCount", baseSuccess + shotSuccess);
        sr.put("recordIds", mergedRecordIds);
        if (!failedTakes.isEmpty()) {
            sr.put("failedTakes", failedTakes);
        }
        return sr;
    }

    private Map<String, Object> buildBatchResultMap(
            ImageBatchJob batch,
            int total,
            List<Long> recordIds,
            List<Map<String, Object>> items,
            List<Map<String, Object>> shotResults,
            List<Map<String, Object>> failedItems) {
        Map<String, Object> resultMap = new LinkedHashMap<>();
        resultMap.put("modelCode", batch.modelCode);
        resultMap.put("totalShots", batch.totalShots);
        resultMap.put("countPerShot", batch.countPerShot);
        resultMap.put("totalSubtasks", total);
        resultMap.put("successCount", recordIds.size());
        resultMap.put("failCount", failedItems.size());
        resultMap.put("recordIds", recordIds);
        resultMap.put("items", items);
        resultMap.put("shots", shotResults);
        if (!failedItems.isEmpty()) {
            resultMap.put("failedItems", failedItems);
        }
        return resultMap;
    }

    private String buildShotGenParamsJson(
            Long parentTaskId,
            Long storyboardId,
            String modelCode,
            String agentCode,
            String aspectRatio,
            String size,
            int takeCount,
            String negativePrompt,
            String userInputText,
            String imagePromptInput,
            int takeIndex,
            long bizSeq,
            String referenceManifestJson) {
        Map<String, Object> genParamsMap = new LinkedHashMap<>();
        genParamsMap.put("parentTaskId", parentTaskId);
        genParamsMap.put("storyboardId", storyboardId);
        genParamsMap.put("modelCode", modelCode);
        genParamsMap.put("agentCode", agentCode);
        genParamsMap.put("aspectRatio", aspectRatio);
        genParamsMap.put("size", size);
        genParamsMap.put("count", takeCount);
        genParamsMap.put("takeIndex", takeIndex);
        genParamsMap.put("bizSeq", bizSeq);
        genParamsMap.put("negativePrompt", negativePrompt);
        genParamsMap.put("userInputText", userInputText);
        genParamsMap.put("imagePromptInput", imagePromptInput);
        if (StrUtil.isNotBlank(referenceManifestJson)) {
            try {
                genParamsMap.put("referenceManifest", OBJECT_MAPPER.readTree(referenceManifestJson));
            } catch (Exception e) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.40",
                        storyboardId,
                        e.getMessage()));
            }
        }
        try {
            return OBJECT_MAPPER.writeValueAsString(genParamsMap);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.41",
                            storyboardId),
                    e);
            return "{\"parentTaskId\":" + parentTaskId + ",\"storyboardId\":" + storyboardId + ",\"takeIndex\":"
                    + takeIndex + ",\"bizSeq\":" + bizSeq + "}";
        }
    }

    private void runAsyncBatch(ImageBatchJob batch) {
        Long taskId = batch.taskId;
        String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
        boolean heartbeatActivated = false;
        try {
            if (assetExtractService.isTaskCancelled(taskId)) {
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
                releaseBatchLocksAndSlots(batch, dispatchToken);
                return;
            }
            if (!updateTaskStatus(taskId, TASK_STATUS_PROCESSING, null, TASK_STATUS_PENDING)) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.42",
                        taskId));
                return;
            }
            assetExtractService.markTaskProcessing(taskId);
            heartbeatActivated = true;
            if (assetExtractService.isTaskCancelled(taskId)) {
                if (updateTaskCancelled(taskId)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
                releaseBatchLocksAndSlots(batch, dispatchToken);
                return;
            }

            int asyncPending = 0;
            boolean cancelledMid = false;
            outer:
            for (ImageGenJob shot : batch.shots) {
                renewLockIfMine(shot.lockKey, shot.lockToken);
                try {
                    assetExtractService.touchTaskProcessing(taskId);
                } catch (Exception ignore) {
                }
                for (int idx = 0; idx < shot.takeSlots.size(); idx++) {
                    int slot = shot.takeSlots.get(idx);
                    if (assetExtractService.isTaskCancelled(taskId)) {
                        cancelledMid = true;
                        break outer;
                    }
                    long bizSeq = Math.addExact(shot.bizSeqBase, slot);
                    String genParamsJson = buildShotGenParamsJson(
                            shot.taskId,
                            shot.storyboard.getId(),
                            shot.modelCode,
                            shot.agentCode,
                            shot.aspectRatio,
                            shot.size,
                            shot.imageCount,
                            shot.negativePrompt,
                            shot.userInputText,
                            shot.userImagePromptInput,
                            slot,
                            bizSeq,
                            shot.referenceManifestJson);
                    try {
                        String reused = reconcileExistingMediaUrl(bizSeq);
                        if (StrUtil.isNotBlank(reused)) {
                            batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, dispatchToken, () -> {
                                persistGenRecordIdempotent(shot, bizSeq, reused, genParamsJson);
                                return null;
                            });
                            continue;
                        }
                        MediaTaskResponse resp = submitSingleImageMedia(shot, bizSeq, genParamsJson, dispatchToken);
                        String st = Objects.isNull(resp) ? null : resp.getStatus();
                        if (TASK_STATUS_SUCCEEDED.equals(st)) {
                            if (Objects.nonNull(resp) && StrUtil.isNotBlank(resp.getOssUrl())) {
                                try {
                                    batchParentSubmissionGuard.executeManagedBusinessCommit(
                                            taskId, dispatchToken, () -> {
                                                persistGenRecordIdempotent(
                                                        shot, bizSeq, resp.getOssUrl(), genParamsJson);
                                                return null;
                                            });
                                } catch (Exception pe) {
                                    log.error(
                                            Messages.get(
                                                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.43",
                                                    taskId,
                                                    bizSeq),
                                            pe);
                                }
                            } else {
                                asyncPending++;
                            }
                        } else if (Objects.nonNull(st) && IMAGE_IN_PROGRESS_STATUSES.contains(st)) {
                            asyncPending++;
                        } else {
                            log.error(Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.44",
                                    taskId,
                                    shot.storyboard.getId(),
                                    st));
                            if (Objects.nonNull(resp) && Objects.nonNull(resp.getTaskId())) {
                                onMediaImageTaskTerminal(resp.getTaskId(), false, null);
                            } else {
                                batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, dispatchToken, () -> {
                                    fanInSupport.incrFail(taskId, "媒体任务提交失败");
                                    return null;
                                });
                            }
                        }
                    } catch (ShotInFlightException inflight) {
                        asyncPending++;
                    } catch (BatchTaskExecutionRejectedException rejected) {
                        cancelledMid = true;
                        break outer;
                    } catch (Exception perItemEx) {
                        log.error(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.45",
                                taskId,
                                shot.storyboard.getId(),
                                slot + 1,
                                perItemEx.getMessage()));
                        int takeNumber = slot + 1;
                        batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, dispatchToken, () -> {
                            fanInSupport.incrFail(
                                    taskId, shot.storyboard.getId(), takeNumber, dispatchToken, perItemEx);
                            return null;
                        });
                    }
                }
            }

            if (cancelledMid || assetExtractService.isTaskCancelled(taskId)) {
                if (cancelImageBatchAtCheckpoint(taskId)) {
                    releaseBatchLocksAndSlots(batch, dispatchToken);
                }
                return;
            }
            if (asyncPending > 0) {
                assetExtractService.touchTaskProcessing(taskId);
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.46",
                        taskId,
                        asyncPending));
                return;
            }
            batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, dispatchToken, () -> {
                finalizeImageBatchIfDone(taskId);
                return null;
            });
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.47",
                            taskId),
                    e);
            TaskErrorResult errorResult = ErrorNormalizer.normalize(e);
            if (updateTaskFailed(taskId, errorResult)) {
                sseManager.sendError(taskId, errorResult);
            }
            releaseBatchLocksAndSlots(batch, dispatchToken);
        } finally {
            if (heartbeatActivated) {
                assetExtractService.deactivateTaskProcessingHeartbeat(taskId);
            }
        }
    }

    private void releaseBatchLocksAndSlots(ImageBatchJob batch, String dispatchToken) {
        for (ShotLock l : batch.shotLocks) {
            releaseLockIfMine(l.key, l.token);
        }
        try {
            assetExtractService.clearCancelFlag(batch.taskId, dispatchToken);
        } catch (Exception ignore) {
        }
        try {
            assetExtractService.releaseTaskSlots(batch.taskId, dispatchToken);
        } catch (Exception ignore) {
        }
    }

    private boolean cancelImageBatchAtCheckpoint(Long taskId) {
        try {
            RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (Objects.isNull(task) || !TASK_STATUS_PROCESSING.equals(task.getStatus())) {
                return false;
            }
            int total = task.getTotalCount() == null ? 0 : task.getTotalCount();
            List<Long> storyboardIds = fanInSupport.parseBatchStoryboardIds(task.getInputSnapshot());
            if (total > 0 && CollectionUtil.isEmpty(storyboardIds)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.48",
                        taskId));
                return false;
            }
            List<RightHandGenRecord> succ = loadSucceededRecordsByParentTask(taskId, storyboardIds);
            int successCount = succ.size();
            int failCount = fanInSupport.getFailCount(taskId);
            int pendingCount = Math.max(total - successCount - failCount, 0);
            Map<String, Object> resultMap = buildFinalizeResultMap(task, succ, total, successCount, failCount);
            resultMap.put("pendingCount", pendingCount);
            String resultJson = null;
            try {
                resultJson = OBJECT_MAPPER.writeValueAsString(resultMap);
            } catch (Exception e) {
                log.warn(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.49",
                                taskId),
                        e);
            }
            boolean updated = updateTaskCancelledWithResult(taskId, resultJson);
            if (updated) {
                try {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                } catch (Exception e) {
                    log.warn(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.50",
                                    taskId),
                            e);
                }
                try {
                    fanInSupport.cleanup(taskId);
                } catch (Exception e) {
                    log.warn(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.51",
                                    taskId),
                            e);
                }
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.52",
                        taskId,
                        total,
                        successCount,
                        failCount,
                        pendingCount));
            }
            return updated;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.53",
                            taskId),
                    e);
            return false;
        }
    }

    private record ImageResumeBillingPlan(
            RightHandExtractTask task,
            AiModelConfigVo modelConfig,
            String aspectRatio,
            String size,
            String negativePrompt,
            List<PreparedShot> shots) {}

    @Override
    public BillingQuoteVO quoteResumeImage(Long taskId, Long userId) {
        ImageResumeBillingPlan plan = prepareImageResumeBillingPlan(taskId, userId);
        List<BillingQuoteVO> items = new ArrayList<>(plan.shots().size());
        for (PreparedShot shot : plan.shots()) {
            MediaImageGenerateRequest request = buildImageMediaRequest(
                    shot.storyboard,
                    shot.finalPrompt,
                    shot.referenceImages,
                    shot.referenceManifestJson,
                    plan.modelConfig(),
                    userId,
                    plan.size(),
                    plan.aspectRatio(),
                    plan.negativePrompt(),
                    Map.of());
            PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareImageBilling(request);
            BillingCalcResult result =
                    billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
            if (result == null || !result.isMatched()) {
                throw new ServiceException(
                        result == null
                                ? Messages.get(
                                        "error.application_core.billing.service.impl.billing_facade_service_impl.4")
                                : result.getErrorMessage());
            }
            items.add(billingQuoteAssembler.single("TASK_RESUME", prepared.modelConfig(), result, shot.takeCount));
        }
        return billingQuoteAssembler.aggregate("TASK_RESUME", items);
    }

    private ImageResumeBillingPlan prepareImageResumeBillingPlan(Long taskId, Long userId) {
        validateUserId(userId);
        if (taskId == null || taskId <= 0) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandExtractTask task = extractTaskService.getById(taskId);
        if (task == null || !DEL_FLAG_NORMAL.equals(task.getDelFlag()) || !Objects.equals(userId, task.getUserId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!TASK_TYPE_STORYBOARD_IMAGE_GENERATE.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
        }
        JsonNode input;
        try {
            input = OBJECT_MAPPER.readTree(StrUtil.blankToDefault(task.getInputSnapshot(), "{}"));
        } catch (Exception e) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        if (input.path("runNo").asInt(0) >= MAX_RUN_NO) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.7"));
        }
        LinkedHashMap<Long, Integer> takeByShot = new LinkedHashMap<>();
        Map<Long, JsonNode> snapshotByShot = new LinkedHashMap<>();
        JsonNode allShots = input.path("allShots");
        if (!allShots.isArray() || allShots.isEmpty()) {
            allShots = input.path("shots");
        }
        if (allShots.isArray()) {
            for (JsonNode node : allShots) {
                long storyboardId = node.path("storyboardId").asLong(0L);
                int takeCount = node.path("takeCount").asInt(0);
                if (storyboardId > 0L && takeCount > 0) {
                    takeByShot.put(storyboardId, takeCount);
                    if (node.hasNonNull("finalPrompt")) snapshotByShot.put(storyboardId, node);
                }
            }
        }
        if (takeByShot.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        Map<Long, TreeSet<Integer>> succeeded = new LinkedHashMap<>();
        for (RightHandGenRecord record : loadSucceededRecordsByParentTask(taskId, takeByShot.keySet())) {
            Long storyboardId = record.getStoryboardId();
            int takeCount = takeByShot.getOrDefault(storyboardId, 0);
            if (takeCount <= 0) {
                continue;
            }
            TreeSet<Integer> slots = succeeded.computeIfAbsent(storyboardId, key -> new TreeSet<>());
            Integer slot = parseTakeIndexFromGenParams(record.getGenParams());
            if (slot != null) {
                if (slot < 0 || slot >= takeCount || slots.contains(slot)) {
                    continue;
                }
            } else {
                for (int index = 0; index < takeCount; index++) {
                    if (!slots.contains(index)) {
                        slot = index;
                        break;
                    }
                }
            }
            if (slot != null) {
                slots.add(slot);
            }
        }
        String modelCode = input.path("modelCode").asText(null);
        String agentCode = input.path("agentCode").asText(DEFAULT_AGENT_CODE);
        if (StrUtil.isBlank(modelCode)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        String capabilityCode = input.path("capabilityCode").asText(null);
        if (StrUtil.isBlank(capabilityCode)) {
            capabilityCode = resolveImageCapability(new ArrayList<>(takeByShot.keySet()), null, userId);
        }
        AiModelConfigVo modelConfig = resolveModelConfig(modelCode, loadAndAssertAgent(agentCode), capabilityCode);
        String userInputText =
                input.hasNonNull("userInputText") ? input.get("userInputText").asText() : null;
        List<PreparedShot> shots = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : takeByShot.entrySet()) {
            int remaining = entry.getValue()
                    - succeeded.getOrDefault(entry.getKey(), new TreeSet<>()).size();
            if (remaining <= 0) {
                continue;
            }
            RightHandStoryboard storyboard = loadAndCheckStoryboard(entry.getKey(), userId);
            JsonNode snapshot = snapshotByShot.get(entry.getKey());
            if (snapshot == null) {
                shots.add(prepareShot(storyboard, false, null, userInputText, userId, remaining, modelConfig, false));
                continue;
            }
            List<String> references = new ArrayList<>();
            snapshot.path("referenceImages").forEach(node -> references.add(node.asText()));
            shots.add(new PreparedShot(
                    storyboard,
                    snapshot.path("finalPrompt").asText(),
                    snapshot.path("rawImagePrompt").asText(),
                    references,
                    snapshot.path("referenceManifestJson").asText(null),
                    null,
                    remaining));
        }
        if (shots.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.51"));
        }
        return new ImageResumeBillingPlan(
                task,
                modelConfig,
                input.hasNonNull("aspectRatio") ? input.get("aspectRatio").asText() : null,
                input.hasNonNull("size") ? input.get("size").asText() : null,
                input.hasNonNull("negativePrompt") ? input.get("negativePrompt").asText() : null,
                List.copyOf(shots));
    }

    @Override
    public StoryboardImageGenerateVO resumeImage(Long taskId, Long userId) {
        ImageResumeBillingPlan preparedResume = prepareImageResumeBillingPlan(taskId, userId);
        validateUserId(userId);
        if (Objects.isNull(taskId) || taskId <= 0) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.54",
                    taskId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandExtractTask task = extractTaskService.getById(taskId);
        if (Objects.isNull(task) || !DEL_FLAG_NORMAL.equals(task.getDelFlag())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }
        if (!Objects.equals(userId, task.getUserId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.55",
                    taskId,
                    task.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        if (!TASK_TYPE_STORYBOARD_IMAGE_GENERATE.equals(task.getTaskType())) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }
        if (!TASK_STATUS_PARTIAL_FAILED.equals(task.getStatus())
                && !TASK_STATUS_FAILED.equals(task.getStatus())
                && !TASK_STATUS_CANCELLED.equals(task.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.56",
                    taskId,
                    task.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
        }
        String originalStatus = task.getStatus();
        String originalInputSnapshot = task.getInputSnapshot();

        JsonNode input;
        try {
            input = OBJECT_MAPPER.readTree(StrUtil.blankToDefault(task.getInputSnapshot(), "{}"));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.57",
                            taskId),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        String agentCode = input.path("agentCode").asText(DEFAULT_AGENT_CODE);
        String modelCode = input.path("modelCode").asText(null);
        String aspectRatio =
                input.hasNonNull("aspectRatio") ? input.get("aspectRatio").asText() : null;
        String size = input.hasNonNull("size") ? input.get("size").asText() : null;
        String negativePrompt =
                input.hasNonNull("negativePrompt") ? input.get("negativePrompt").asText() : null;
        String userInputText =
                input.hasNonNull("userInputText") ? input.get("userInputText").asText() : null;
        int perShotCount = input.path("countPerShot").asInt(1);
        boolean overwriteExistingFinal = !input.has("overwriteExistingFinal")
                || input.path("overwriteExistingFinal").asBoolean(true);
        int priorRunNo = input.path("runNo").asInt(0);
        if (priorRunNo >= MAX_RUN_NO) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.58",
                    taskId,
                    priorRunNo));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.7"));
        }
        int newRunNo = priorRunNo + 1;
        Integer originalTotalCount = task.getTotalCount();

        java.util.LinkedHashMap<Long, Integer> origTakeByShot = new java.util.LinkedHashMap<>();
        Map<Long, JsonNode> frozenShots = new LinkedHashMap<>();
        JsonNode allShotsNode = input.path("allShots");
        if (!allShotsNode.isArray() || allShotsNode.isEmpty()) {
            allShotsNode = input.path("shots");
        }
        if (allShotsNode.isArray()) {
            for (JsonNode an : allShotsNode) {
                long sid = an.path("storyboardId").asLong(0);
                int tc = an.path("takeCount").asInt(0);
                if (sid > 0 && tc > 0) {
                    origTakeByShot.put(sid, tc);
                    if (an.hasNonNull("finalPrompt")) frozenShots.put(sid, an);
                }
            }
        }
        if (origTakeByShot.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.59",
                    taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
        int originalTotalShots = origTakeByShot.size();

        List<Long> seedRecordIds = new ArrayList<>();
        List<Map<String, Object>> seedItems = new ArrayList<>();
        List<Map<String, Object>> seedShotResults = new ArrayList<>();
        Map<Long, Map<String, Object>> seedShotPrior = new LinkedHashMap<>();
        Map<Long, Map<String, Object>> priorShotFull = new LinkedHashMap<>();
        Map<Long, Integer> remainByShot = new LinkedHashMap<>();
        Map<Long, List<Long>> recordsByShot = new LinkedHashMap<>();
        Map<Long, TreeSet<Integer>> succeededSlotsByShot = new LinkedHashMap<>();
        List<RightHandGenRecord> doneRecords = loadSucceededRecordsByParentTask(taskId, origTakeByShot.keySet());
        for (RightHandGenRecord rec : doneRecords) {
            Long sid = rec.getStoryboardId();
            if (Objects.isNull(sid)) {
                continue;
            }
            int takeCount = origTakeByShot.getOrDefault(sid, 0);
            recordsByShot.computeIfAbsent(sid, k -> new ArrayList<>()).add(rec.getId());
            seedRecordIds.add(rec.getId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("storyboardId", sid);
            m.put("recordId", rec.getId());
            if (StrUtil.isNotBlank(rec.getFileUrl())) {
                m.put("imageUrl", rec.getFileUrl());
            }
            seedItems.add(m);
            TreeSet<Integer> slots = succeededSlotsByShot.computeIfAbsent(sid, k -> new TreeSet<>());
            Integer slot = parseTakeIndexFromGenParams(rec.getGenParams());
            if (slot == null || slot < 0 || slot >= takeCount || slots.contains(slot)) {
                slot = null;
                for (int j = 0; j < takeCount; j++) {
                    if (!slots.contains(j)) {
                        slot = j;
                        break;
                    }
                }
            }
            if (slot != null && slot >= 0 && slot < takeCount) {
                slots.add(slot);
            }
        }

        Map<Long, Integer> shotOrdinalById = new LinkedHashMap<>();
        int ordSeq = 0;
        for (Long sid : origTakeByShot.keySet()) {
            shotOrdinalById.put(sid, ordSeq++);
        }
        Map<Long, List<Integer>> missingSlotsByShot = new LinkedHashMap<>();

        for (Map.Entry<Long, Integer> en : origTakeByShot.entrySet()) {
            Long sid = en.getKey();
            int takeCount = en.getValue();
            TreeSet<Integer> succeeded = succeededSlotsByShot.getOrDefault(sid, new TreeSet<>());
            List<Integer> missing = new ArrayList<>();
            for (int j = 0; j < takeCount; j++) {
                if (!succeeded.contains(j)) {
                    missing.add(j);
                }
            }
            int successCount = takeCount - missing.size();
            List<Long> records = recordsByShot.getOrDefault(sid, java.util.Collections.emptyList());
            if (missing.isEmpty()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("storyboardId", sid);
                m.put("takeCount", takeCount);
                m.put("successCount", successCount);
                m.put("recordIds", new ArrayList<>(records));
                seedShotResults.add(m);
                continue;
            }
            remainByShot.put(sid, missing.size());
            missingSlotsByShot.put(sid, missing);
            Map<String, Object> full = new LinkedHashMap<>();
            full.put("storyboardId", sid);
            full.put("takeCount", takeCount);
            full.put("successCount", successCount);
            full.put("recordIds", new ArrayList<>(records));
            priorShotFull.put(sid, full);
            if (successCount > 0) {
                Map<String, Object> prior = new LinkedHashMap<>();
                prior.put("takeCount", takeCount);
                prior.put("successCount", successCount);
                prior.put("recordIds", new ArrayList<>(records));
                seedShotPrior.put(sid, prior);
            }
        }
        int seedSuccessCount = seedRecordIds.size();

        if (remainByShot.isEmpty()) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.60",
                    taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.51"));
        }
        if (StrUtil.isBlank(modelCode)) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }

        RightHandAgent agent = loadAndAssertAgent(agentCode);
        String capabilityCode = input.path("capabilityCode").asText(null);
        if (StrUtil.isBlank(capabilityCode)) {
            capabilityCode = resolveImageCapability(new ArrayList<>(remainByShot.keySet()), null, userId);
        }
        AiModelConfigVo modelConfig = resolveModelConfig(modelCode, agent, capabilityCode);
        String resolvedModelCode = modelConfig.getModelCode();
        Long modelId = modelConfig.getId();

        final String userInputF = userInputText;
        Map<Long, PreparedShot> plannedShots = preparedResume.shots().stream()
                .collect(Collectors.toMap(
                        shot -> shot.storyboard.getId(), shot -> shot, (left, right) -> left, LinkedHashMap::new));
        List<PreparedShot> prepared = new ArrayList<>();
        List<ShotLock> heldLocks = new ArrayList<>();
        boolean forcePartial = false;
        Long projectId = null;
        Long episodeId = null;
        try {
            Map<Long, RightHandStoryboard> resumeStoryboards = new LinkedHashMap<>();
            try {
                for (Long id : remainByShot.keySet()) {
                    RightHandStoryboard sb = loadAndCheckStoryboard(id, userId);
                    resumeStoryboards.put(id, sb);
                    String lockKey = FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_IMAGE_GENERATE + ":" + id;
                    String token = acquireShotLock(lockKey, id);
                    if (token == null) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.media.service.impl.media_generation_service_impl.8"));
                    }
                    heldLocks.add(new ShotLock(lockKey, token));
                    if (projectId == null) {
                        projectId = sb.getProjectId();
                        episodeId = sb.getEpisodeId();
                    }
                }
                for (Map.Entry<Long, Integer> entry : remainByShot.entrySet()) {
                    Long id = entry.getKey();
                    int remain = entry.getValue();
                    PreparedShot ps = plannedShots.get(id);
                    if (ps == null || ps.takeCount != remain) {
                        throw new ServiceException(
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.8"));
                    }
                    if (frozenShots.containsKey(id)) {
                        prepared.add(ps);
                        continue;
                    }
                    PreparedShot applied = prepareShot(
                            resumeStoryboards.get(id), false, null, userInputF, userId, remain, modelConfig, true);
                    if (!Objects.equals(ps.finalPrompt, applied.finalPrompt)
                            || !Objects.equals(ps.referenceImages, applied.referenceImages)) {
                        throw new ServiceException(
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.8"));
                    }
                    prepared.add(ps);
                }
            } catch (RuntimeException e) {
                for (ShotLock held : heldLocks) {
                    releaseLockIfMine(held.key, held.token);
                }
                heldLocks.clear();
                throw e;
            }
            if (prepared.isEmpty()) {
                for (ShotLock l : heldLocks) {
                    releaseLockIfMine(l.key, l.token);
                }
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.51"));
            }
            int newSubtasks = prepared.stream().mapToInt(p -> p.takeCount).sum();

            Map<String, Object> newSnap = new LinkedHashMap<>();
            List<Long> resumeIds = new ArrayList<>();
            List<Map<String, Object>> resumeShots = new ArrayList<>();
            for (int i = 0; i < prepared.size(); i++) {
                PreparedShot ps = prepared.get(i);
                resumeIds.add(ps.storyboard.getId());
                Map<String, Object> s = new LinkedHashMap<>();
                s.put("storyboardId", ps.storyboard.getId());
                s.put("takeCount", ps.takeCount);
                s.put("lockToken", heldLocks.get(i).token);
                resumeShots.add(s);
            }
            newSnap.put("storyboardIds", resumeIds);
            newSnap.put("agentCode", agentCode);
            newSnap.put("modelCode", resolvedModelCode);
            newSnap.put("capabilityCode", modelConfig.getCapabilityCode());
            newSnap.put("aspectRatio", aspectRatio);
            newSnap.put("size", size);
            newSnap.put("negativePrompt", negativePrompt);
            newSnap.put("userInputText", userInputText);
            newSnap.put("countPerShot", perShotCount);
            newSnap.put("overwriteExistingFinal", overwriteExistingFinal);
            newSnap.put("shots", resumeShots);
            List<Object> allShotsOut = new ArrayList<>();
            for (Map.Entry<Long, Integer> e : origTakeByShot.entrySet()) {
                JsonNode frozen = frozenShots.get(e.getKey());
                if (frozen != null) {
                    allShotsOut.add(frozen);
                    continue;
                }
                Map<String, Object> a = new LinkedHashMap<>();
                a.put("storyboardId", e.getKey());
                a.put("takeCount", e.getValue());
                allShotsOut.add(a);
            }
            newSnap.put("allShots", allShotsOut);
            newSnap.put("runNo", newRunNo);
            newSnap.put("priorTotalCount", originalTotalCount);
            batchTaskSlotService.attachSnapshotMetadata(newSnap, batchTaskSlotService.reservationFromTask(task));
            String newSnapJson;
            try {
                newSnapJson = OBJECT_MAPPER.writeValueAsString(newSnap);
            } catch (Exception e) {
                for (ShotLock l : heldLocks) {
                    releaseLockIfMine(l.key, l.token);
                }
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.61",
                                taskId),
                        e);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }

            LambdaUpdateWrapper<RightHandExtractTask> toPending = Wrappers.lambdaUpdate();
            toPending.eq(RightHandExtractTask::getId, taskId);
            toPending.in(
                    RightHandExtractTask::getStatus,
                    TASK_STATUS_PARTIAL_FAILED,
                    TASK_STATUS_FAILED,
                    TASK_STATUS_CANCELLED);
            toPending.set(RightHandExtractTask::getStatus, TASK_STATUS_PENDING);
            toPending.set(RightHandExtractTask::getTotalCount, seedSuccessCount + newSubtasks);
            toPending.set(RightHandExtractTask::getInputSnapshot, newSnapJson);
            toPending
                    .set(RightHandExtractTask::getErrorMessage, null)
                    .set(RightHandExtractTask::getErrorDetailJson, null);
            toPending.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            int casRows;
            try {
                casRows = extractTaskService.getBaseMapper().update(null, toPending);
            } catch (RuntimeException ex) {
                for (ShotLock l : heldLocks) {
                    releaseLockIfMine(l.key, l.token);
                }
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.62",
                                taskId),
                        ex);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }
            if (casRows == 0) {
                for (ShotLock l : heldLocks) {
                    releaseLockIfMine(l.key, l.token);
                }
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.63",
                        taskId));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
            }

            boolean enqueued;
            try {
                try {
                    assetExtractService.clearCancelFlag(taskId, task.getBillingTraceId());
                } catch (Exception ignore) {
                }
                enqueued = buildJobsAndEnqueue(
                        taskId,
                        projectId,
                        episodeId,
                        userId,
                        resolvedModelCode,
                        modelId,
                        modelConfig,
                        agentCode,
                        aspectRatio,
                        size,
                        negativePrompt,
                        userInputF,
                        perShotCount,
                        prepared,
                        heldLocks,
                        newSubtasks,
                        originalTotalShots,
                        seedSuccessCount,
                        seedRecordIds,
                        seedItems,
                        seedShotResults,
                        seedShotPrior,
                        newRunNo,
                        forcePartial,
                        overwriteExistingFinal,
                        shotOrdinalById,
                        missingSlotsByShot);
            } catch (RuntimeException ex) {
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.64",
                                taskId),
                        ex);
                releaseLocksAndRollbackResume(
                        taskId, heldLocks, originalTotalCount, originalStatus, originalInputSnapshot);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }
            if (!enqueued) {
                releaseLocksAndRollbackResume(
                        taskId, heldLocks, originalTotalCount, originalStatus, originalInputSnapshot);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            }

            StoryboardImageGenerateVO vo = new StoryboardImageGenerateVO();
            vo.setTaskId(taskId);
            vo.setStatus(TASK_STATUS_PENDING);
            vo.setModelName(resolvedModelCode);
            vo.setTotalShots(prepared.size());
            vo.setCountPerShot(perShotCount);
            vo.setTotalSubtasks(newSubtasks);
            List<StoryboardImageGenerateVO.ShotResult> voItems = new ArrayList<>();
            for (PreparedShot ps : prepared) {
                voItems.add(new StoryboardImageGenerateVO.ShotResult(ps.storyboard.getId(), true, null));
            }
            vo.setItems(voItems);
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.65",
                    taskId,
                    prepared.size(),
                    newSubtasks,
                    seedSuccessCount));
            return vo;
        } catch (RuntimeException e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.66",
                            taskId),
                    e);
            throw e;
        }
    }

    private String reconcileExistingMediaUrl(long bizTaskId) {
        List<RightHandMediaTask> tasks;
        try {
            tasks = rightHandMediaTaskMapper.selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                    .select(RightHandMediaTask::getId, RightHandMediaTask::getStatus, RightHandMediaTask::getOssUrl)
                    .eq(RightHandMediaTask::getBizTaskType, BIZ_TASK_TYPE)
                    .eq(RightHandMediaTask::getBizTaskId, bizTaskId));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.67",
                            bizTaskId),
                    e);
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.9"));
        }
        if (CollectionUtil.isEmpty(tasks)) {
            return null;
        }
        boolean blockRegenerate = false;
        for (RightHandMediaTask t : tasks) {
            String st = t.getStatus();
            if (TASK_STATUS_SUCCEEDED.equals(st)) {
                if (StrUtil.isNotBlank(t.getOssUrl())) {
                    return t.getOssUrl();
                }
                blockRegenerate = true;
            } else if (!TASK_STATUS_FAILED.equals(st)) {
                blockRegenerate = true;
            }
        }
        if (blockRegenerate) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.68",
                    bizTaskId));
            throw new ShotInFlightException();
        }
        return null;
    }

    private MediaTaskResponse submitSingleImageMedia(
            ImageGenJob job, long bizSeq, String genParamsJson, String dispatchToken) {
        RightHandStoryboard storyboard = job.storyboard;
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("storyboardId", storyboard.getId());
        ctx.put("modelId", job.modelId);
        ctx.put("finalPrompt", job.finalPrompt);
        ctx.put("userInputText", StrUtil.blankToDefault(job.userImagePromptInput, job.rawImagePrompt));
        ctx.put("genParams", genParamsJson);
        ctx.put("bizSeq", bizSeq);
        ctx.put("overwriteExistingFinal", job.overwriteExistingFinal);
        ctx.put("executionTraceId", dispatchToken);
        MediaImageGenerateRequest imageRequest = buildImageMediaRequest(
                storyboard,
                job.finalPrompt,
                job.referenceImages,
                job.referenceManifestJson,
                job.modelConfig,
                job.userId,
                job.size,
                job.aspectRatio,
                job.negativePrompt,
                Map.of(OPT_KEY_CTX, ctx));
        imageRequest.setBizTaskType(BIZ_TASK_TYPE);
        imageRequest.setBizTaskId(bizSeq);

        return batchParentSubmissionGuard.executeManagedTask(
                job.taskId, dispatchToken, () -> mediaGenerationService.generateImage(imageRequest));
    }

    private MediaImageGenerateRequest buildImageMediaRequest(
            RightHandStoryboard storyboard,
            String prompt,
            List<String> referenceImages,
            String referenceManifestJson,
            AiModelConfigVo modelConfig,
            Long userId,
            String size,
            String aspectRatio,
            String negativePrompt,
            Map<String, Object> extraOptions) {
        MediaImageGenerateRequest request = new MediaImageGenerateRequest();
        request.setPrompt(prompt);
        request.setModelName(modelConfig.getModelCode());
        request.setCapabilityCode(modelConfig.getCapabilityCode());
        request.setBusinessFuncCode(modelConfig.getBusinessFuncCode());
        request.setUserId(userId);
        request.setProjectId(storyboard.getProjectId());
        request.setEpisodeId(storyboard.getEpisodeId());
        request.setNegativePrompt(negativePrompt);
        request.setSize(size);
        request.setExpectedImageCount(1);
        Map<String, Object> options = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(referenceImages)) {
            request.setReferenceImageUrl(referenceImages.get(0));
            options.put("referenceImages", new ArrayList<>(referenceImages));
        }
        if (StrUtil.isNotBlank(referenceManifestJson)) {
            options.put("referenceManifest", referenceManifestJson);
            request.setStoredReferenceImages(
                    storyboardImageBindings.storedReferences(referenceManifestJson, referenceImages));
        }
        if (StrUtil.isNotBlank(aspectRatio)) {
            options.put("aspect_ratio", aspectRatio);
        }
        options.put("force_single", true);
        if (extraOptions != null) {
            options.putAll(extraOptions);
        }
        request.setOptions(options);
        agentDefaultParamsApplier.applyToImage(new AgentModelDefault(modelConfig.getModelCode()), request, modelConfig);
        return request;
    }

    private static final class ShotInFlightException extends RuntimeException {
        ShotInFlightException() {
            super("处理中");
        }
    }

    private static final class ImageGenJob {
        final Long taskId;
        final Long userId;
        final RightHandStoryboard storyboard;
        final String modelCode;
        final Long modelId;
        final AiModelConfigVo modelConfig;
        final String finalPrompt;
        final String rawImagePrompt;
        final List<String> referenceImages;
        final String referenceManifestJson;
        final int imageCount;
        final String aspectRatio;
        final String size;
        final String negativePrompt;
        final String userInputText;
        final String userImagePromptInput;
        final String agentCode;
        final long bizSeqBase;
        final List<Integer> takeSlots;
        final String lockKey;
        final String lockToken;
        final boolean overwriteExistingFinal;

        ImageGenJob(
                Long taskId,
                Long userId,
                RightHandStoryboard storyboard,
                String modelCode,
                Long modelId,
                AiModelConfigVo modelConfig,
                String finalPrompt,
                String rawImagePrompt,
                List<String> referenceImages,
                String referenceManifestJson,
                int imageCount,
                String aspectRatio,
                String size,
                String negativePrompt,
                String userInputText,
                String userImagePromptInput,
                String agentCode,
                long bizSeqBase,
                List<Integer> takeSlots,
                String lockKey,
                String lockToken,
                boolean overwriteExistingFinal) {
            this.taskId = taskId;
            this.userId = userId;
            this.storyboard = storyboard;
            this.modelCode = modelCode;
            this.modelId = modelId;
            this.modelConfig = modelConfig;
            this.finalPrompt = finalPrompt;
            this.rawImagePrompt = rawImagePrompt;
            this.referenceImages = (referenceImages == null)
                    ? java.util.Collections.emptyList()
                    : java.util.Collections.unmodifiableList(new ArrayList<>(referenceImages));
            this.referenceManifestJson = referenceManifestJson;
            this.imageCount = imageCount;
            this.aspectRatio = aspectRatio;
            this.size = size;
            this.negativePrompt = negativePrompt;
            this.userInputText = userInputText;
            this.userImagePromptInput = userImagePromptInput;
            this.agentCode = agentCode;
            this.bizSeqBase = bizSeqBase;
            this.takeSlots = (takeSlots == null)
                    ? java.util.Collections.emptyList()
                    : java.util.Collections.unmodifiableList(new ArrayList<>(takeSlots));
            this.lockKey = lockKey;
            this.lockToken = lockToken;
            this.overwriteExistingFinal = overwriteExistingFinal;
        }
    }

    private static final class ImageBatchJob {
        final Long taskId;
        final Long userId;
        final String modelCode;
        final int countPerShot;
        final int totalShots;
        final int totalSubtasks;
        final int seedSuccessCount;
        final int runNo;
        final List<ImageGenJob> shots;
        final List<ShotLock> shotLocks;
        final List<Long> seedRecordIds;
        final List<Map<String, Object>> seedItems;
        final List<Map<String, Object>> seedShotResults;
        final Map<Long, Map<String, Object>> seedShotPrior;
        final boolean forcePartial;

        ImageBatchJob(
                Long taskId,
                Long userId,
                String modelCode,
                int countPerShot,
                int totalShots,
                int totalSubtasks,
                int seedSuccessCount,
                int runNo,
                List<ImageGenJob> shots,
                List<ShotLock> shotLocks,
                List<Long> seedRecordIds,
                List<Map<String, Object>> seedItems,
                List<Map<String, Object>> seedShotResults,
                Map<Long, Map<String, Object>> seedShotPrior,
                boolean forcePartial) {
            this.taskId = taskId;
            this.userId = userId;
            this.modelCode = modelCode;
            this.countPerShot = countPerShot;
            this.totalShots = totalShots;
            this.totalSubtasks = totalSubtasks;
            this.seedSuccessCount = seedSuccessCount;
            this.runNo = runNo;
            this.shots = (shots == null) ? java.util.Collections.emptyList() : shots;
            this.shotLocks = (shotLocks == null) ? new ArrayList<>() : shotLocks;
            this.seedRecordIds = (seedRecordIds == null) ? new ArrayList<>() : seedRecordIds;
            this.seedItems = (seedItems == null) ? new ArrayList<>() : seedItems;
            this.seedShotResults = (seedShotResults == null) ? new ArrayList<>() : seedShotResults;
            this.seedShotPrior = (seedShotPrior == null) ? java.util.Collections.emptyMap() : seedShotPrior;
            this.forcePartial = forcePartial;
        }
    }

    private Long persistGenRecord(ImageGenJob job, long bizSeq, String imageUrl, String genParamsJson) {
        RightHandStoryboard storyboard = job.storyboard;
        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(job.userId);
        record.setProjectId(storyboard.getProjectId());
        record.setEpisodeId(storyboard.getEpisodeId());
        record.setStoryboardId(storyboard.getId());
        record.setGenType(GEN_TYPE_IMAGE);
        record.setModelId(job.modelId);
        record.setPromptText(job.finalPrompt);
        record.setUserInputText(StrUtil.blankToDefault(job.userImagePromptInput, job.rawImagePrompt));
        record.setFileUrl(imageUrl);
        record.setGenParams(genParamsJson);
        record.setBizSeq(bizSeq);
        record.setStatus(1);
        record.setIsSelected(job.overwriteExistingFinal ? SELECTED_YES : SELECTED_NO);
        record.setDelFlag(DEL_FLAG_NORMAL);
        record.setCreateTime(DateUtils.getNowDate());
        record.setCreateBy(String.valueOf(job.userId));
        try {
            rightHandGenRecordService.save(record);
        } catch (DuplicateKeyException dup) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.69",
                    bizSeq,
                    storyboard.getId()));
            markExistingImageRecordAsFinal(bizSeq, job.userId, job.overwriteExistingFinal);
            return null;
        }
        markStoryboardFinalImage(storyboard.getId(), record.getId(), job.userId, job.overwriteExistingFinal);
        return record.getId();
    }

    private static final String OPT_KEY_CTX = "sbzImageGenCtx";

    @Autowired
    private MediaGenFanInSupport fanInSupport;

    private void persistGenRecordIdempotent(ImageGenJob shot, long bizSeq, String imageUrl, String genParamsJson) {
        RightHandGenRecord existing = loadGenRecordByBizSeq(bizSeq);
        if (Objects.nonNull(existing)) {
            Long recordUserId = Objects.nonNull(existing.getUserId()) ? existing.getUserId() : shot.userId;
            markStoryboardFinalImage(
                    existing.getStoryboardId(), existing.getId(), recordUserId, shot.overwriteExistingFinal);
            return;
        }
        persistGenRecord(shot, bizSeq, imageUrl, genParamsJson);
    }

    private RightHandGenRecord loadGenRecordByBizSeq(long bizSeq) {
        try {
            return rightHandGenRecordService
                    .list(Wrappers.<RightHandGenRecord>lambdaQuery()
                            .select(
                                    RightHandGenRecord::getId,
                                    RightHandGenRecord::getStoryboardId,
                                    RightHandGenRecord::getUserId)
                            .eq(RightHandGenRecord::getBizSeq, bizSeq)
                            .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                            .last("limit 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.70",
                            bizSeq),
                    e);
            return null;
        }
    }

    private void markExistingImageRecordAsFinal(long bizSeq, Long fallbackUserId, boolean overwriteExistingFinal) {
        RightHandGenRecord existing = loadGenRecordByBizSeq(bizSeq);
        if (Objects.isNull(existing)) {
            return;
        }
        Long userId = Objects.nonNull(existing.getUserId()) ? existing.getUserId() : fallbackUserId;
        markStoryboardFinalImage(existing.getStoryboardId(), existing.getId(), userId, overwriteExistingFinal);
    }

    @Override
    public void onMediaImageTaskTerminal(Long mediaTaskId, boolean success, String ossUrl) {
        RightHandMediaTask mt = rightHandMediaTaskMapper.selectById(mediaTaskId);
        if (Objects.isNull(mt) || Objects.isNull(mt.getBizTaskId())) {
            return;
        }
        long bizSeq = mt.getBizTaskId();
        Long parentTaskId = fanInSupport.decodeParentTaskId(bizSeq);
        Map<String, Object> ctx = extractCtxFromMediaTask(mt);
        String executionTraceId = ctx.get("executionTraceId") instanceof String trace ? trace : null;
        try {
            batchParentSubmissionGuard.executeManagedBusinessCommit(parentTaskId, executionTraceId, () -> {
                boolean contextConsumed = false;
                try {
                    if (success && StrUtil.isNotBlank(ossUrl)) {
                        contextConsumed = persistGenRecordFromCtx(mt, bizSeq, ossUrl);
                    } else if (!success) {
                        fanInSupport.incrFail(parentTaskId);
                        contextConsumed = true;
                    }
                } catch (Exception e) {
                    log.error(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.71",
                                    mediaTaskId,
                                    bizSeq),
                            e);
                    fanInSupport.incrFail(parentTaskId, "任务数据处理异常: " + e.getMessage());
                }
                finalizeImageBatchIfDone(parentTaskId);
                if (contextConsumed) {
                    mediaTaskArchiveService.removeConsumedFanInContext(mediaTaskId, OPT_KEY_CTX);
                }
                return null;
            });
        } catch (BatchTaskExecutionRejectedException rejected) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.72",
                    mediaTaskId,
                    parentTaskId));
        }
    }

    private boolean persistGenRecordFromCtx(RightHandMediaTask mt, long bizSeq, String ossUrl) {
        RightHandGenRecord existing = loadGenRecordByBizSeq(bizSeq);
        Map<String, Object> ctx = extractCtxFromMediaTask(mt);
        if (Objects.nonNull(existing)) {
            if (CollectionUtil.isNotEmpty(ctx)) {
                Long recordUserId = Objects.nonNull(existing.getUserId()) ? existing.getUserId() : mt.getUserId();
                markStoryboardFinalImage(
                        existing.getStoryboardId(), existing.getId(), recordUserId, resolveOverwriteExistingFinal(ctx));
            }
            return true;
        }
        if (CollectionUtil.isEmpty(ctx)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.73",
                    mt.getId(),
                    bizSeq));
            fanInSupport.incrFail(fanInSupport.decodeParentTaskId(bizSeq), "任务数据处理异常: 媒体上下文缺失");
            return false;
        }
        Long storyboardId = ctx.get("storyboardId") instanceof Number n ? n.longValue() : null;
        if (Objects.isNull(storyboardId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.74",
                    mt.getId(),
                    bizSeq));
            fanInSupport.incrFail(fanInSupport.decodeParentTaskId(bizSeq), "任务数据处理异常: 分镜标识缺失");
            return false;
        }
        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(mt.getUserId());
        record.setProjectId(mt.getProjectId());
        record.setEpisodeId(mt.getEpisodeId());
        record.setStoryboardId(storyboardId);
        record.setGenType(GEN_TYPE_IMAGE);
        record.setModelId(ctx.get("modelId") instanceof Number n ? n.longValue() : null);
        record.setPromptText((String) ctx.get("finalPrompt"));
        record.setUserInputText((String) ctx.get("userInputText"));
        record.setFileUrl(ossUrl);
        record.setGenParams((String) ctx.get("genParams"));
        record.setBizSeq(bizSeq);
        record.setStatus(1);
        boolean overwriteExistingFinal = resolveOverwriteExistingFinal(ctx);
        record.setIsSelected(overwriteExistingFinal ? SELECTED_YES : SELECTED_NO);
        record.setDelFlag(DEL_FLAG_NORMAL);
        record.setCreateTime(DateUtils.getNowDate());
        record.setCreateBy(String.valueOf(mt.getUserId()));
        try {
            rightHandGenRecordService.save(record);
        } catch (DuplicateKeyException dup) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.75",
                    bizSeq,
                    storyboardId));
            markExistingImageRecordAsFinal(bizSeq, mt.getUserId(), overwriteExistingFinal);
            return true;
        }
        markStoryboardFinalImage(storyboardId, record.getId(), mt.getUserId(), overwriteExistingFinal);
        return true;
    }

    private void markStoryboardFinalImage(
            Long storyboardId, Long recordId, Long userId, boolean overwriteExistingFinal) {
        if (Objects.isNull(storyboardId) || Objects.isNull(recordId) || Objects.isNull(userId)) {
            return;
        }
        try {
            LambdaUpdateWrapper<RightHandStoryboard> update = Wrappers.lambdaUpdate();
            update.eq(RightHandStoryboard::getId, storyboardId);
            update.eq(RightHandStoryboard::getUserId, userId);
            update.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
            if (!overwriteExistingFinal) {
                update.isNull(RightHandStoryboard::getFinalImageId);
            }
            update.set(RightHandStoryboard::getFinalImageId, recordId);
            update.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
            update.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
            boolean updated = rightHandStoryboardService.update(update);
            if (!updated) {
                if (!overwriteExistingFinal) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.76",
                            storyboardId,
                            recordId,
                            userId));
                } else {
                    log.warn(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.77",
                            storyboardId,
                            recordId,
                            userId));
                }
                return;
            }
            if (!overwriteExistingFinal) {
                LambdaUpdateWrapper<RightHandGenRecord> selectRecord = Wrappers.lambdaUpdate();
                selectRecord.eq(RightHandGenRecord::getId, recordId);
                selectRecord.eq(RightHandGenRecord::getUserId, userId);
                selectRecord.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
                selectRecord.set(RightHandGenRecord::getIsSelected, SELECTED_YES);
                selectRecord.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
                selectRecord.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
                rightHandGenRecordService.update(selectRecord);
            }
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.78",
                            storyboardId,
                            recordId),
                    e);
        }
    }

    private boolean resolveOverwriteExistingFinal(Map<String, Object> ctx) {
        Object value = ctx.get("overwriteExistingFinal");
        return !(value instanceof Boolean flag) || flag;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractCtxFromMediaTask(RightHandMediaTask mt) {
        if (Objects.isNull(mt) || StrUtil.isBlank(mt.getRequestJson())) {
            return java.util.Collections.emptyMap();
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(mt.getRequestJson());
            JsonNode opt = root.path("options").path(OPT_KEY_CTX);
            if (opt.isMissingNode() || opt.isNull()) {
                return java.util.Collections.emptyMap();
            }
            return OBJECT_MAPPER.convertValue(opt, Map.class);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.79",
                            mt.getId()),
                    e);
            return java.util.Collections.emptyMap();
        }
    }

    @Override
    public void finalizeImageBatchIfDone(Long taskId) {
        if (Objects.isNull(taskId)) {
            return;
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || !TASK_STATUS_PROCESSING.equals(task.getStatus())) {
            return;
        }
        int total = task.getTotalCount() == null ? 0 : task.getTotalCount();
        List<Long> storyboardIds = fanInSupport.parseBatchStoryboardIds(task.getInputSnapshot());
        List<RightHandGenRecord> succ = loadSucceededRecordsByParentTask(taskId, storyboardIds);
        int successCount = succ.size();
        int failCount = fanInSupport.getFailCount(taskId);
        if (successCount + failCount < total) {
            return;
        }
        if (!fanInSupport.tryWinFinalize(taskId)) {
            return;
        }
        try {
            Map<String, Object> resultMap = buildFinalizeResultMap(task, succ, total, successCount, failCount);
            String resultJson;
            try {
                resultJson = OBJECT_MAPPER.writeValueAsString(resultMap);
            } catch (Exception e) {
                resultJson = null;
            }

            if (assetExtractService.isTaskCancelled(taskId)) {
                if (updateTaskCancelledWithResult(taskId, resultJson)) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.80",
                        taskId,
                        total,
                        successCount,
                        failCount));
                return;
            }

            if (successCount == 0) {
                TaskErrorResult errorResult =
                        fanInSupport.resolveRepresentativeFailure(taskId, BIZ_TASK_TYPE, task.getModelCode());
                if (updateTaskFailed(taskId, errorResult, resultJson)) {
                    sseManager.sendError(taskId, errorResult);
                }
            } else if (failCount > 0) {
                if (updateTaskPartialFailed(taskId, total, resultJson)) {
                    sseManager.sendPartialFailed(
                            taskId,
                            resultMap,
                            Messages.get("error.application_core.rps.sse.asset_extract_sse_manager.1"));
                }
            } else {
                if (updateTaskSuccess(taskId, total, resultJson)) {
                    sseManager.sendComplete(taskId, resultMap);
                }
            }
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.81",
                    taskId,
                    total,
                    successCount,
                    failCount));
        } finally {
            releaseShotLocksFromSnapshot(task);
            try {
                assetExtractService.clearCancelFlag(taskId, task.getBillingTraceId());
            } catch (Exception ignore) {
            }
            try {
                assetExtractService.releaseTaskSlots(taskId, task.getBillingTraceId());
            } catch (Exception ignore) {
            }
            fanInSupport.cleanup(taskId);
        }
    }

    private void releaseShotLocksFromSnapshot(RightHandExtractTask task) {
        if (Objects.isNull(task)) {
            return;
        }
        for (MediaGenFanInSupport.ShotLockRef ref : fanInSupport.parseShotLocks(task.getInputSnapshot())) {
            releaseLockIfMine(
                    FORM_LOCK_PREFIX + TASK_TYPE_STORYBOARD_IMAGE_GENERATE + ":" + ref.storyboardId, ref.lockToken);
        }
    }

    private Map<String, Object> buildFinalizeResultMap(
            RightHandExtractTask task, List<RightHandGenRecord> succ, int total, int successCount, int failCount) {
        List<Map<String, Object>> items = new ArrayList<>();
        List<Long> recordIds = new ArrayList<>();
        Map<Long, List<Long>> byShot = new LinkedHashMap<>();
        for (RightHandGenRecord r : succ) {
            recordIds.add(r.getId());
            Map<String, Object> it = new LinkedHashMap<>();
            it.put("storyboardId", r.getStoryboardId());
            it.put("recordId", r.getId());
            it.put("imageUrl", r.getFileUrl());
            items.add(it);
            byShot.computeIfAbsent(r.getStoryboardId(), k -> new ArrayList<>()).add(r.getId());
        }
        List<Map<String, Object>> shots = new ArrayList<>();
        for (Map.Entry<Long, List<Long>> e : byShot.entrySet()) {
            Map<String, Object> sr = new LinkedHashMap<>();
            sr.put("storyboardId", e.getKey());
            sr.put("successCount", e.getValue().size());
            sr.put("recordIds", e.getValue());
            shots.add(sr);
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("modelCode", task.getModelCode());
        map.put("totalSubtasks", total);
        map.put("successCount", successCount);
        map.put("failCount", failCount);
        map.put("failedItems", fanInSupport.resolveFailureItems(task, BIZ_TASK_TYPE));
        map.put("recordIds", recordIds);
        map.put("items", items);
        map.put("shots", shots);
        return map;
    }

    private List<RightHandGenRecord> loadSucceededRecordsByParentTask(
            Long taskId, java.util.Collection<Long> storyboardIds) {
        if (Objects.isNull(taskId) || CollectionUtil.isEmpty(storyboardIds)) {
            return new ArrayList<>();
        }
        try {
            long lowerBizSeq = Math.multiplyExact(taskId, MediaGenFanInSupport.BIZ_SEQ_PARENT_FACTOR);
            long upperBizSeq = Math.addExact(lowerBizSeq, MediaGenFanInSupport.BIZ_SEQ_PARENT_FACTOR);
            return rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                    .select(
                            RightHandGenRecord::getId,
                            RightHandGenRecord::getStoryboardId,
                            RightHandGenRecord::getFileUrl,
                            RightHandGenRecord::getGenParams,
                            RightHandGenRecord::getCreateTime)
                    .in(RightHandGenRecord::getStoryboardId, storyboardIds)
                    .eq(RightHandGenRecord::getStatus, 1)
                    .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                    .ge(RightHandGenRecord::getBizSeq, lowerBizSeq)
                    .lt(RightHandGenRecord::getBizSeq, upperBizSeq)
                    .orderByAsc(RightHandGenRecord::getBizSeq));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.82",
                            taskId),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.21"));
        }
    }

    private Integer parseTakeIndexFromGenParams(String genParams) {
        if (StrUtil.isBlank(genParams)) {
            return null;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(genParams);
            JsonNode ti = node.get("takeIndex");
            if (ti != null && ti.canConvertToInt()) {
                return ti.asInt();
            }
            return null;
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.83",
                    e.getMessage()));
            return null;
        }
    }

    private boolean hasActiveTaskInDb(Long storyboardId) {
        if (Objects.isNull(storyboardId)) {
            return false;
        }
        String coarse = String.valueOf(storyboardId);
        List<RightHandExtractTask> candidates = extractTaskService.list(Wrappers.<RightHandExtractTask>lambdaQuery()
                .select(RightHandExtractTask::getId, RightHandExtractTask::getInputSnapshot)
                .eq(RightHandExtractTask::getTaskType, TASK_TYPE_STORYBOARD_IMAGE_GENERATE)
                .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_QUEUED, TASK_STATUS_PROCESSING)
                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                .like(RightHandExtractTask::getInputSnapshot, coarse));
        if (CollectionUtil.isEmpty(candidates)) {
            return false;
        }
        for (RightHandExtractTask t : candidates) {
            if (snapshotContainsStoryboard(t.getInputSnapshot(), storyboardId)) {
                return true;
            }
        }
        return false;
    }

    private boolean snapshotContainsStoryboard(String inputSnapshot, Long storyboardId) {
        if (StrUtil.isBlank(inputSnapshot) || Objects.isNull(storyboardId)) {
            return false;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(inputSnapshot);
            JsonNode ids = node.path("storyboardIds");
            if (ids.isArray()) {
                for (JsonNode n : ids) {
                    if (n.canConvertToLong() && n.asLong() == storyboardId) {
                        return true;
                    }
                }
            }
            return false;
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.84",
                    storyboardId,
                    e.getMessage()));
            return true;
        }
    }

    private boolean updateTaskStatus(Long taskId, String newStatus, String errorMessage, String expectedStatus) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, expectedStatus);
        update.set(RightHandExtractTask::getStatus, newStatus);
        if (StrUtil.isNotBlank(errorMessage)) {
            update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                    .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        return rows > 0;
    }

    private boolean updateTaskSuccess(Long taskId, int totalCount, String resultJson) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_SUCCEEDED);
        update.set(RightHandExtractTask::getTotalCount, totalCount);
        update.set(RightHandExtractTask::getErrorMessage, null).set(RightHandExtractTask::getErrorDetailJson, null);
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.85",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private boolean updateTaskPartialFailed(Long taskId, int totalCount, String resultJson) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.eq(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_PARTIAL_FAILED);
        update.set(RightHandExtractTask::getTotalCount, totalCount);
        update.set(RightHandExtractTask::getErrorMessage, null).set(RightHandExtractTask::getErrorDetailJson, null);
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.86",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private boolean updateTaskFailed(Long taskId, String errorMessage) {
        return updateTaskFailed(taskId, ErrorNormalizer.normalizeByMessage(errorMessage));
    }

    private boolean updateTaskFailed(Long taskId, TaskErrorResult errorResult) {
        return updateTaskFailed(taskId, errorResult, null);
    }

    private boolean updateTaskFailed(Long taskId, TaskErrorResult errorResult, String resultJson) {
        String safeMsg = StrUtil.blankToDefault(errorResult.getRawMessage(), errorResult.getUserMessage());
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
        update.set(
                        RightHandExtractTask::getErrorMessage,
                        StrUtil.sub(MediaTaskPayloadSanitizer.sanitizeForStorage(safeMsg), 0, 255))
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.write(errorResult));
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.87",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private boolean updateTaskCancelled(Long taskId) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED);
        update.set(RightHandExtractTask::getErrorMessage, "用户取消")
                .set(
                        RightHandExtractTask::getErrorDetailJson,
                        TaskErrorSnapshot.fromMessage(
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6")));
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.88",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private boolean updateTaskCancelledWithResult(Long taskId, String resultJson) {
        LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
        update.set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED);
        update.set(RightHandExtractTask::getErrorMessage, "用户取消")
                .set(
                        RightHandExtractTask::getErrorDetailJson,
                        TaskErrorSnapshot.fromMessage(
                                Messages.get(
                                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6")));
        if (StrUtil.isNotBlank(resultJson)) {
            update.set(RightHandExtractTask::getResultData, resultJson);
        }
        update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, update);
        if (rows == 0) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.89",
                    taskId));
            return false;
        }
        releaseWorkflowSlot(taskId);
        return true;
    }

    private void releaseWorkflowSlot(Long taskId) {
        batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(taskId));
    }

    private void releaseLocksAndRollbackResume(
            Long taskId,
            List<ShotLock> heldLocks,
            Integer originalTotalCount,
            String originalStatus,
            String originalInputSnapshot) {
        try {
            LambdaUpdateWrapper<RightHandExtractTask> rollback = Wrappers.lambdaUpdate();
            rollback.eq(RightHandExtractTask::getId, taskId);
            rollback.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_QUEUED);
            rollback.set(RightHandExtractTask::getStatus, originalStatus);
            if (Objects.nonNull(originalTotalCount)) {
                rollback.set(RightHandExtractTask::getTotalCount, originalTotalCount);
            }
            if (StrUtil.isNotBlank(originalInputSnapshot)) {
                rollback.set(RightHandExtractTask::getInputSnapshot, originalInputSnapshot);
            }
            rollback.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            extractTaskService.getBaseMapper().update(null, rollback);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_image_generation_service_impl.90",
                            taskId),
                    e);
        }
        if (CollectionUtil.isNotEmpty(heldLocks)) {
            for (ShotLock l : heldLocks) {
                releaseLockIfMine(l.key, l.token);
            }
        }
    }
}

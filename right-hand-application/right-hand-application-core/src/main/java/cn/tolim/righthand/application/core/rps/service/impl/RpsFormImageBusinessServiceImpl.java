package cn.tolim.righthand.application.core.rps.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.common.vo.BatchOperationResultVO;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuoteService;
import cn.tolim.righthand.application.core.media.util.MediaBytesFetcher;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.media.util.PublicMediaHttp;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageCreateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageListRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageUpdateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormImageUpscaleRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsSceneFormImageSplitRequest;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver;
import cn.tolim.righthand.application.core.rps.service.IFormImageSelectionService;
import cn.tolim.righthand.application.core.rps.service.IRpsFormImageBusinessService;
import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import cn.tolim.righthand.application.core.rps.vo.RpsFormImageDetailVO;
import cn.tolim.righthand.application.core.rps.vo.RpsSceneFormImageBatchSplitVO;
import cn.tolim.righthand.application.core.rps.vo.RpsSceneFormImageSplitVO;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.image.ManagedImageIO;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.integration.rocketmq.config.RocketMqConfigManager;
import cn.tolim.righthand.communal.integration.rocketmq.core.MqTemplateFactory;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class RpsFormImageBusinessServiceImpl implements IRpsFormImageBusinessService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String DEL_FLAG_DELETED = "2";
    private static final String STATUS_NORMAL = "0";
    private static final String MODEL_TYPE_IMAGE = "image";
    private static final String FUNC_CODE_IMAGE_UPSCALE = "image_upscale";
    private static final List<String> UPLOAD_OFFICIAL = List.of("upload", "official");
    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String ASSET_TYPE_SCENE = "scene";
    private static final String ASSET_TYPE_PROP = "prop";
    private static final List<String> SPLIT_POSITION_LABELS = List.of("主视", "反打", "左立面", "右立面");
    private static final String SPLIT_CHILD_SOURCE_TYPE = "upload";
    private static final String FORM_IMAGE_SOURCE_TYPE_AI_AUTO = "ai_auto";
    private static final String FORM_IMAGE_SOURCE_TYPE_EDIT_CHAT = "ai_edit_chat";
    private static final String TASK_TYPE_FORM_EDIT_CHAT = "form_edit_chat";

    private static final String SPLIT_SOURCE_NAME_SUFFIX = "_" + String.join(",", SPLIT_POSITION_LABELS);

    private static final String SPLIT_CHILD_IMAGE_FORMAT = "png";

    private static final long MAX_SOURCE_IMAGE_BYTES = 10L * 1024 * 1024;

    private static final int DOWNLOAD_TIMEOUT_MS = 15000;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final List<String> RESOLUTION_RANK = List.of("1k", "2k", "3k", "4k", "8k");

    private static final Set<String> IMAGE_IN_PROGRESS_STATUSES =
            Set.of("INIT", "PENDING", "QUEUED", "PROCESSING", "WAIT_POLL", "WAIT_CALLBACK");
    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_TYPE_IMAGE_UPSCALE = "image_upscale";
    private static final long IMAGE_POLL_TIMEOUT_SECONDS = 600L;
    private static final long IMAGE_POLL_INTERVAL_SECONDS = 5L;
    private static final String UPSCALE_FALLBACK_PROMPT = "高清增强，保持原图内容不变";
    private static final String UPSCALE_LOCK_PREFIX = "asset:form:lock:image_upscale:";
    private static final long UPSCALE_LOCK_TTL_SECONDS = 900L;
    private static final String MQ_TOPIC = "ASSET_EXTRACT_TOPIC";
    private static final String MQ_TAG_UPSCALE = "image_upscale";

    @Autowired
    private IRightHandRolePropSceneFormImageService rpsFormImageService;

    @Autowired
    private IFormImageSelectionService formImageSelectionService;

    @Autowired
    private cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService mediaOssCleanupService;

    @Autowired
    private IRightHandRolePropSceneFormService rpsFormService;

    @Autowired
    private IRightHandRolePropSceneService rpsService;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.model.definition.BusinessModelResolver businessModelResolver;

    @Autowired
    private IRightHandAiModelService rightHandAiModelService;

    @Autowired
    private IRightHandAiModelFuncConfigService rightHandAiModelFuncConfigService;

    @Autowired
    private IMediaGenerationService mediaGenerationService;

    @Autowired
    private MediaBillingQuoteService mediaBillingQuoteService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private OssConfigManager ossConfigManager;

    @Autowired
    private OssTemplate ossTemplate;

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private RocketMqConfigManager rocketMqConfigManager;

    @Autowired
    private MqTemplateFactory mqTemplateFactory;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.TaskQueueService taskQueueService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager sseManager;

    @Autowired
    private cn.tolim.righthand.application.core.rps.service.IAssetExtractService assetExtractService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.queue.DualModeTaskDispatcher dualModeTaskDispatcher;

    @Override
    @Transactional
    public RpsAssetVO createImage(RpsFormImageCreateRequest request, Long userId) {
        String sourceType = request.getSourceType();
        if (StrUtil.isBlank(sourceType) || !UPLOAD_OFFICIAL.contains(sourceType)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.1", sourceType));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.rps_business_service_impl.4"));
        }

        LambdaQueryWrapper<RightHandRolePropSceneForm> formQuery = Wrappers.lambdaQuery();
        formQuery.eq(RightHandRolePropSceneForm::getId, request.getFormId());
        formQuery.eq(RightHandRolePropSceneForm::getUserId, userId);
        formQuery.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        RightHandRolePropSceneForm form = rpsFormService.getOne(formQuery);
        if (Objects.isNull(form)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.2",
                    request.getFormId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.44"));
        }

        LambdaQueryWrapper<RightHandRolePropSceneFormImage> existsQuery = Wrappers.lambdaQuery();
        existsQuery.eq(RightHandRolePropSceneFormImage::getFormId, form.getId());
        existsQuery.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        existsQuery.select(RightHandRolePropSceneFormImage::getId);
        long existingCount = rpsFormImageService.count(existsQuery);

        RightHandRolePropScene asset = rpsService.getById(form.getAssetId());
        String defaultName = StrUtil.isNotBlank(form.getName()) ? form.getName() : "形态";

        Date now = DateUtils.getNowDate();
        RightHandRolePropSceneFormImage img = new RightHandRolePropSceneFormImage();
        img.setFormId(form.getId());
        img.setAssetId(form.getAssetId());
        img.setProjectId(form.getProjectId());
        img.setEpisodeId(form.getEpisodeId());
        img.setUserId(userId);
        img.setName(StrUtil.blankToDefault(request.getName(), defaultName));
        img.setImageUrl(request.getImageUrl());
        img.setSourceType(sourceType);
        img.setSortOrder((int) existingCount);
        img.setIsUse(0);
        img.setImageStatus("completed");
        img.setDelFlag(DEL_FLAG_NORMAL);
        img.setCreateTime(now);
        img.setCreateBy(String.valueOf(userId));
        img.setUpdateTime(now);
        img.setUpdateBy(String.valueOf(userId));
        rpsFormImageService.save(img);

        return RpsAssetVO.builder()
                .id(form.getAssetId())
                .assetType(Objects.nonNull(asset) ? asset.getAssetType() : null)
                .assetName(Objects.nonNull(asset) ? asset.getName() : null)
                .imgId(img.getId())
                .build();
    }

    @Override
    @Transactional
    public void deleteImage(Long imageId, Long userId) {
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> q = Wrappers.lambdaQuery();
        q.select(RightHandRolePropSceneFormImage::getId);
        q.eq(RightHandRolePropSceneFormImage::getId, imageId);
        q.eq(RightHandRolePropSceneFormImage::getUserId, userId);
        q.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        RightHandRolePropSceneFormImage img = rpsFormImageService.getOne(q);
        if (Objects.isNull(img)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.3", imageId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.59"));
        }

        rpsFormImageService
                .getBaseMapper()
                .delete(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .eq(RightHandRolePropSceneFormImage::getId, imageId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId));

        mediaOssCleanupService.cleanupFiles(java.util.Collections.singletonList(img.getImageUrl()));
    }

    @Override
    @Transactional
    public java.util.List<String> enableReferencesAndCollectMissing(
            Long projectId, Long userId, java.util.Collection<String> names) {
        ReferenceEnablePlan plan = planReferenceEnable(projectId, userId, names);
        applyReferenceEnablePlan(plan, userId);
        return plan.missingNames();
    }

    @Override
    public ReferenceEnablePlan planReferenceEnable(Long projectId, Long userId, java.util.Collection<String> names) {
        List<String> missing = new ArrayList<>();
        if (CollectionUtil.isEmpty(names)) {
            return new ReferenceEnablePlan(projectId, missing, List.of());
        }
        java.util.Set<String> nameSet = names.stream()
                .filter(StrUtil::isNotBlank)
                .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
        if (nameSet.isEmpty()) {
            return new ReferenceEnablePlan(projectId, missing, List.of());
        }
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            return new ReferenceEnablePlan(projectId, new ArrayList<>(nameSet), List.of());
        }
        List<RightHandRolePropSceneFormImage> imgs =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getName,
                                RightHandRolePropSceneFormImage::getIsUse,
                                RightHandRolePropSceneFormImage::getImageUrl,
                                RightHandRolePropSceneFormImage::getSortOrder)
                        .eq(RightHandRolePropSceneFormImage::getProjectId, projectId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getIsSplitSource, 0)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL));
        Map<String, List<RightHandRolePropSceneFormImage>> usableByName = new LinkedHashMap<>();
        if (CollectionUtil.isNotEmpty(imgs)) {
            for (RightHandRolePropSceneFormImage img : imgs) {
                if (StrUtil.isBlank(img.getImageUrl())) {
                    continue;
                }
                usableByName
                        .computeIfAbsent(
                                StoryboardImageReferenceResolver.normalizeAssetRefName(img.getName()),
                                k -> new ArrayList<>())
                        .add(img);
            }
        }
        List<Long> toEnable = new ArrayList<>();
        for (String name : nameSet) {
            List<RightHandRolePropSceneFormImage> group = null;
            for (String key : StoryboardImageReferenceResolver.candidateLookupKeys(name)) {
                group = usableByName.get(key);
                if (CollectionUtil.isNotEmpty(group)) {
                    break;
                }
            }
            if (CollectionUtil.isEmpty(group)) {
                missing.add(name);
                continue;
            }
            boolean hasActiveUsable = group.stream().anyMatch(i -> Objects.nonNull(i.getIsUse()) && i.getIsUse() == 1);
            if (hasActiveUsable) {
                continue;
            }
            RightHandRolePropSceneFormImage latest = group.stream()
                    .max(java.util.Comparator.comparing((RightHandRolePropSceneFormImage i) ->
                                    Objects.isNull(i.getSortOrder()) ? Integer.MIN_VALUE : i.getSortOrder())
                            .thenComparing(RightHandRolePropSceneFormImage::getId))
                    .orElse(null);
            if (Objects.nonNull(latest)) {
                toEnable.add(latest.getId());
            }
        }
        if (CollectionUtil.isNotEmpty(missing)) {
            return new ReferenceEnablePlan(projectId, missing, List.of());
        }
        return new ReferenceEnablePlan(projectId, missing, toEnable);
    }

    @Override
    @Transactional
    public void applyReferenceEnablePlan(ReferenceEnablePlan plan, Long userId) {
        if (plan == null
                || CollectionUtil.isEmpty(plan.imageIdsToEnable())
                || CollectionUtil.isNotEmpty(plan.missingNames())
                || Objects.isNull(userId)) {
            return;
        }
        List<Long> toEnable = plan.imageIdsToEnable();
        if (CollectionUtil.isNotEmpty(toEnable)) {
            List<Long> orderedIds = toEnable.stream()
                    .filter(Objects::nonNull)
                    .distinct()
                    .sorted()
                    .toList();
            orderedIds.forEach(imageId -> formImageSelectionService.selectImage(imageId, userId));
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.4",
                    plan.projectId(),
                    userId,
                    orderedIds.size(),
                    orderedIds));
        }
    }

    @Override
    @Transactional
    public RpsFormImageDetailVO updateImage(RpsFormImageUpdateRequest request, Long userId) {
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> q = Wrappers.lambdaQuery();
        q.select(RightHandRolePropSceneFormImage::getId);
        q.eq(RightHandRolePropSceneFormImage::getId, request.getImageId());
        q.eq(RightHandRolePropSceneFormImage::getUserId, userId);
        q.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        RightHandRolePropSceneFormImage img = rpsFormImageService.getOne(q);
        if (Objects.isNull(img)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.5",
                    request.getImageId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.59"));
        }

        Date now = DateUtils.getNowDate();
        LambdaUpdateWrapper<RightHandRolePropSceneFormImage> upd = Wrappers.lambdaUpdate();
        upd.eq(RightHandRolePropSceneFormImage::getId, request.getImageId());
        upd.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        boolean anyField = false;
        if (StrUtil.isNotBlank(request.getName())) {
            upd.set(RightHandRolePropSceneFormImage::getName, request.getName());
            anyField = true;
        }
        if (StrUtil.isNotBlank(request.getImageUrl())) {
            upd.set(RightHandRolePropSceneFormImage::getImageUrl, request.getImageUrl());
            anyField = true;
        }
        if (Objects.nonNull(request.getDescriptionIndex())) {
            upd.set(RightHandRolePropSceneFormImage::getDescriptionIndex, request.getDescriptionIndex());
            anyField = true;
        }
        if (Objects.nonNull(request.getReferenceImages())) {
            String json = null;
            if (CollectionUtil.isNotEmpty(request.getReferenceImages())) {
                try {
                    json = OBJECT_MAPPER.writeValueAsString(request.getReferenceImages());
                } catch (Exception e) {
                    log.error(Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.6",
                            request.getImageId(),
                            e.getMessage()));
                    throw new RuntimeException(Messages.get(
                            "error.application_core.rps.service.impl.rps_form_image_business_service_impl.1"));
                }
            }
            upd.set(RightHandRolePropSceneFormImage::getReferenceImages, json);
            anyField = true;
        }
        if (!anyField) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.7",
                    request.getImageId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.rps_business_service_impl.9"));
        }
        upd.set(RightHandRolePropSceneFormImage::getUpdateTime, now);
        upd.set(RightHandRolePropSceneFormImage::getUpdateBy, String.valueOf(userId));
        rpsFormImageService.update(upd);

        RightHandRolePropSceneFormImage updated = rpsFormImageService.getOne(
                detailImageSelectWrapper().eq(RightHandRolePropSceneFormImage::getId, request.getImageId()));
        RightHandRolePropSceneForm form = rpsFormService.getById(updated.getFormId());
        RightHandRolePropScene asset = Objects.nonNull(form) ? rpsService.getById(form.getAssetId()) : null;
        return buildDetailVO(updated, form, asset);
    }

    @Override
    public List<RpsFormImageDetailVO> queryImageList(RpsFormImageListRequest request, Long userId) {
        if (Objects.isNull(request)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.8", userId));
            throw new RuntimeException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        if (Objects.isNull(request.getFormId()) && StrUtil.isBlank(request.getAssetType())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.9", userId));
            throw new RuntimeException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }

        Set<Long> scopedAssetIds = null;
        if (Objects.isNull(request.getFormId())) {
            LambdaQueryWrapper<RightHandRolePropScene> scopeQ = Wrappers.lambdaQuery();
            scopeQ.select(RightHandRolePropScene::getId);
            scopeQ.eq(RightHandRolePropScene::getUserId, userId);
            scopeQ.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
            scopeQ.eq(RightHandRolePropScene::getAssetType, request.getAssetType());
            if (Objects.nonNull(request.getAssetId())) {
                scopeQ.eq(RightHandRolePropScene::getId, request.getAssetId());
            }
            if (Objects.nonNull(request.getProjectId())) {
                scopeQ.eq(RightHandRolePropScene::getProjectId, request.getProjectId());
            }
            if (Objects.nonNull(request.getEpisodeId()) && request.getEpisodeId() > 0L) {
                scopeQ.in(RightHandRolePropScene::getEpisodeId, 0L, request.getEpisodeId());
            } else if (Objects.nonNull(request.getEpisodeId())) {
                scopeQ.eq(RightHandRolePropScene::getEpisodeId, request.getEpisodeId());
            }
            scopedAssetIds = rpsService.list(scopeQ).stream()
                    .map(RightHandRolePropScene::getId)
                    .collect(Collectors.toSet());
            if (CollectionUtil.isEmpty(scopedAssetIds)) {
                return new ArrayList<>();
            }
        }

        LambdaQueryWrapper<RightHandRolePropSceneFormImage> imgQuery = Wrappers.lambdaQuery();
        imgQuery.select(
                RightHandRolePropSceneFormImage::getId,
                RightHandRolePropSceneFormImage::getFormId,
                RightHandRolePropSceneFormImage::getAssetId,
                RightHandRolePropSceneFormImage::getProjectId,
                RightHandRolePropSceneFormImage::getEpisodeId,
                RightHandRolePropSceneFormImage::getName,
                RightHandRolePropSceneFormImage::getImageUrl,
                RightHandRolePropSceneFormImage::getSourceType,
                RightHandRolePropSceneFormImage::getDescriptionIndex,
                RightHandRolePropSceneFormImage::getReferenceImages,
                RightHandRolePropSceneFormImage::getBatchNo,
                RightHandRolePropSceneFormImage::getSortOrder,
                RightHandRolePropSceneFormImage::getIsUse,
                RightHandRolePropSceneFormImage::getImageStatus,
                RightHandRolePropSceneFormImage::getFailReason,
                RightHandRolePropSceneFormImage::getIsSplitSource,
                RightHandRolePropSceneFormImage::getIsSplitChild);
        imgQuery.eq(RightHandRolePropSceneFormImage::getUserId, userId);
        imgQuery.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        if (Objects.nonNull(request.getFormId())) {
            imgQuery.eq(RightHandRolePropSceneFormImage::getFormId, request.getFormId());
        } else {
            imgQuery.in(RightHandRolePropSceneFormImage::getAssetId, scopedAssetIds);
        }
        if (Objects.nonNull(request.getIsUse())) {
            imgQuery.eq(RightHandRolePropSceneFormImage::getIsUse, request.getIsUse());
        }
        imgQuery.orderByAsc(RightHandRolePropSceneFormImage::getSortOrder);
        imgQuery.orderByAsc(RightHandRolePropSceneFormImage::getCreateTime);
        List<RightHandRolePropSceneFormImage> imgs = rpsFormImageService.list(imgQuery);
        if (CollectionUtil.isEmpty(imgs)) {
            return new ArrayList<>();
        }
        boolean hasAiAutoImages =
                imgs.stream().anyMatch(i -> Objects.equals(FORM_IMAGE_SOURCE_TYPE_AI_AUTO, i.getSourceType()));

        Set<Long> formIds = imgs.stream()
                .map(RightHandRolePropSceneFormImage::getFormId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, RightHandRolePropSceneForm> formMap = new java.util.HashMap<>();
        if (CollectionUtil.isNotEmpty(formIds)) {
            LambdaQueryWrapper<RightHandRolePropSceneForm> formQuery = Wrappers.lambdaQuery();
            if (hasAiAutoImages) {
                formQuery.select(
                        RightHandRolePropSceneForm::getId,
                        RightHandRolePropSceneForm::getName,
                        RightHandRolePropSceneForm::getAssetId,
                        RightHandRolePropSceneForm::getPromptText);
            } else {
                formQuery.select(
                        RightHandRolePropSceneForm::getId,
                        RightHandRolePropSceneForm::getName,
                        RightHandRolePropSceneForm::getAssetId);
            }
            formQuery.in(RightHandRolePropSceneForm::getId, formIds);
            formQuery.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
            formMap = rpsFormService.list(formQuery).stream()
                    .collect(Collectors.toMap(RightHandRolePropSceneForm::getId, f -> f, (a, b) -> a));
        }

        Set<Long> assetIds = imgs.stream()
                .map(RightHandRolePropSceneFormImage::getAssetId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, RightHandRolePropScene> assetMap = new java.util.HashMap<>();
        if (CollectionUtil.isNotEmpty(assetIds)) {
            LambdaQueryWrapper<RightHandRolePropScene> assetQuery = Wrappers.lambdaQuery();
            assetQuery.select(
                    RightHandRolePropScene::getId,
                    RightHandRolePropScene::getName,
                    RightHandRolePropScene::getAssetType,
                    RightHandRolePropScene::getProjectId,
                    RightHandRolePropScene::getEpisodeId);
            assetQuery.in(RightHandRolePropScene::getId, assetIds);
            assetQuery.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
            assetMap = rpsService.list(assetQuery).stream()
                    .collect(Collectors.toMap(RightHandRolePropScene::getId, a -> a, (a, b) -> a));
        }

        Map<Long, String> projectStyleMap = loadProjectPublicStyles(imgs, assetMap, userId);
        Map<Long, String> editRawPromptMap = loadEditChatRawPrompts(imgs, userId);

        Map<Long, RightHandRolePropSceneForm> finalFormMap = formMap;
        Map<Long, RightHandRolePropScene> finalAssetMap = assetMap;
        return imgs.stream()
                .map(i -> {
                    RightHandRolePropSceneForm form = finalFormMap.get(i.getFormId());
                    RightHandRolePropScene asset = finalAssetMap.get(i.getAssetId());
                    String promptText = resolveDisplayPromptText(i, form, asset, projectStyleMap, editRawPromptMap);
                    return buildDetailVO(i, form, asset, promptText);
                })
                .collect(Collectors.toList());
    }

    private Map<Long, String> loadProjectPublicStyles(
            List<RightHandRolePropSceneFormImage> imgs, Map<Long, RightHandRolePropScene> assetMap, Long userId) {
        Set<Long> projectIds = imgs.stream()
                .filter(i -> Objects.equals(FORM_IMAGE_SOURCE_TYPE_AI_AUTO, i.getSourceType()))
                .map(i -> {
                    if (Objects.nonNull(i.getProjectId())) {
                        return i.getProjectId();
                    }
                    RightHandRolePropScene asset = assetMap.get(i.getAssetId());
                    return Objects.nonNull(asset) ? asset.getProjectId() : null;
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (CollectionUtil.isEmpty(projectIds)) {
            return new HashMap<>();
        }
        List<RightHandComicProject> projects = projectService.list(Wrappers.<RightHandComicProject>lambdaQuery()
                .select(RightHandComicProject::getId, RightHandComicProject::getVideoStyleValue)
                .in(RightHandComicProject::getId, projectIds)
                .eq(RightHandComicProject::getUserId, userId)
                .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, String> styleMap = new HashMap<>();
        for (RightHandComicProject project : projects) {
            if (Objects.nonNull(project.getId())) {
                styleMap.put(project.getId(), project.getVideoStyleValue());
            }
        }
        return styleMap;
    }

    private Map<Long, String> loadEditChatRawPrompts(List<RightHandRolePropSceneFormImage> imgs, Long userId) {
        Set<Long> taskIds = imgs.stream()
                .filter(i -> Objects.equals(FORM_IMAGE_SOURCE_TYPE_EDIT_CHAT, i.getSourceType()))
                .map(RightHandRolePropSceneFormImage::getBatchNo)
                .map(this::parseTaskId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (CollectionUtil.isEmpty(taskIds)) {
            return new HashMap<>();
        }
        List<RightHandExtractTask> tasks = extractTaskService.list(Wrappers.<RightHandExtractTask>lambdaQuery()
                .select(RightHandExtractTask::getId, RightHandExtractTask::getInputSnapshot)
                .in(RightHandExtractTask::getId, taskIds)
                .eq(RightHandExtractTask::getUserId, userId)
                .eq(RightHandExtractTask::getTaskType, TASK_TYPE_FORM_EDIT_CHAT)
                .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, String> rawPromptMap = new HashMap<>();
        for (RightHandExtractTask task : tasks) {
            String rawPrompt = extractRawPrompt(task.getInputSnapshot());
            if (StrUtil.isNotBlank(rawPrompt)) {
                rawPromptMap.put(task.getId(), rawPrompt);
            }
        }
        return rawPromptMap;
    }

    private String resolveDisplayPromptText(
            RightHandRolePropSceneFormImage img,
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            Map<Long, String> projectStyleMap,
            Map<Long, String> editRawPromptMap) {
        if (Objects.equals(FORM_IMAGE_SOURCE_TYPE_AI_AUTO, img.getSourceType())) {
            Long projectId = Objects.nonNull(img.getProjectId())
                    ? img.getProjectId()
                    : Objects.nonNull(asset) ? asset.getProjectId() : null;
            String styleValue = Objects.nonNull(projectId) ? projectStyleMap.get(projectId) : null;
            return resolveAiAutoPromptText(form, asset, img.getDescriptionIndex(), styleValue);
        }
        if (Objects.equals(FORM_IMAGE_SOURCE_TYPE_EDIT_CHAT, img.getSourceType())) {
            Long taskId = parseTaskId(img.getBatchNo());
            return Objects.nonNull(taskId) ? editRawPromptMap.get(taskId) : null;
        }
        return null;
    }

    private String resolveAiAutoPromptText(
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            Integer descriptionIndex,
            String videoStyleValue) {
        if (Objects.isNull(form) || Objects.isNull(asset)) {
            return null;
        }
        String businessPrompt;
        if (Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType())) {
            businessPrompt = extractCharacterBusinessPrompt(form.getPromptText(), descriptionIndex);
        } else if (Objects.equals(ASSET_TYPE_SCENE, asset.getAssetType())
                || Objects.equals(ASSET_TYPE_PROP, asset.getAssetType())) {
            businessPrompt = extractScenePropBusinessPrompt(form.getPromptText());
        } else {
            return null;
        }
        if (StrUtil.isBlank(businessPrompt)) {
            return null;
        }
        String normalizedPrompt = businessPrompt.trim();
        if (StrUtil.isBlank(videoStyleValue)) {
            return normalizedPrompt;
        }
        return normalizedPrompt + "\n\n使用风格：" + videoStyleValue.trim();
    }

    private String extractCharacterBusinessPrompt(String promptText, Integer descriptionIndex) {
        if (StrUtil.isBlank(promptText)) {
            return null;
        }
        String cleaned = stripJsonFence(promptText);
        if (!looksLikeJson(cleaned)) {
            return cleaned;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(cleaned);
            if (Objects.isNull(root) || !root.isObject()) {
                return null;
            }
            JsonNode descriptions = firstPresentNode(root, "descriptions", "description", "人物特征");
            if (Objects.isNull(descriptions)) {
                return null;
            }
            if (descriptions.isTextual()) {
                return StrUtil.isBlank(descriptions.asText()) ? null : descriptions.asText();
            }
            if (descriptions.isArray() && !descriptions.isEmpty()) {
                int index = Objects.nonNull(descriptionIndex)
                                && descriptionIndex >= 0
                                && descriptionIndex < descriptions.size()
                        ? descriptionIndex
                        : 0;
                JsonNode selected = descriptions.get(index);
                return Objects.nonNull(selected) && selected.isTextual() && StrUtil.isNotBlank(selected.asText())
                        ? selected.asText()
                        : null;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String extractScenePropBusinessPrompt(String promptText) {
        if (StrUtil.isBlank(promptText)) {
            return null;
        }
        String cleaned = stripJsonFence(promptText);
        if (!looksLikeJson(cleaned)) {
            return cleaned;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(cleaned);
            JsonNode target = root;
            if (Objects.nonNull(root) && root.isArray()) {
                target = root.isEmpty() ? null : root.get(0);
            }
            if (Objects.isNull(target) || !target.isObject()) {
                return null;
            }
            JsonNode prompt = target.get("prompt");
            return Objects.nonNull(prompt) && prompt.isTextual() && StrUtil.isNotBlank(prompt.asText())
                    ? prompt.asText()
                    : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String extractRawPrompt(String inputSnapshot) {
        if (StrUtil.isBlank(inputSnapshot)) {
            return null;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(inputSnapshot);
            JsonNode rawPrompt = Objects.nonNull(root) && root.isObject() ? root.get("rawPrompt") : null;
            return Objects.nonNull(rawPrompt) && rawPrompt.isTextual() && StrUtil.isNotBlank(rawPrompt.asText())
                    ? rawPrompt.asText()
                    : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private Long parseTaskId(String batchNo) {
        if (StrUtil.isBlank(batchNo)) {
            return null;
        }
        try {
            long taskId = Long.parseLong(batchNo.trim());
            return taskId > 0L ? taskId : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private JsonNode firstPresentNode(JsonNode root, String... fieldNames) {
        for (String fieldName : fieldNames) {
            JsonNode node = root.get(fieldName);
            if (Objects.nonNull(node) && !node.isNull()) {
                return node;
            }
        }
        return null;
    }

    private String stripJsonFence(String raw) {
        String trimmed = raw.trim();
        if (!trimmed.startsWith("```")) {
            return trimmed;
        }
        int firstLineEnd = trimmed.indexOf('\n');
        int lastFence = trimmed.lastIndexOf("```");
        if (firstLineEnd < 0 || lastFence <= firstLineEnd) {
            return trimmed;
        }
        return trimmed.substring(firstLineEnd + 1, lastFence).trim();
    }

    private boolean looksLikeJson(String text) {
        return StrUtil.isNotBlank(text) && (text.startsWith("{") || text.startsWith("["));
    }

    private RpsFormImageDetailVO buildDetailVO(
            RightHandRolePropSceneFormImage img, RightHandRolePropSceneForm form, RightHandRolePropScene asset) {
        return buildDetailVO(img, form, asset, null);
    }

    private RpsFormImageDetailVO buildDetailVO(
            RightHandRolePropSceneFormImage img,
            RightHandRolePropSceneForm form,
            RightHandRolePropScene asset,
            String promptText) {
        String assetType = Objects.nonNull(asset) ? asset.getAssetType() : null;
        boolean canSplit = ASSET_TYPE_SCENE.equals(assetType)
                && Objects.equals(0, img.getIsSplitSource())
                && Objects.equals(0, img.getIsSplitChild());
        List<String> referenceImages =
                mediaUrlResolver.toFullUrls(deserializeReferenceImages(img.getReferenceImages()));
        return RpsFormImageDetailVO.builder()
                .id(img.getId())
                .formId(img.getFormId())
                .formName(Objects.nonNull(form) ? form.getName() : null)
                .assetId(img.getAssetId())
                .assetName(Objects.nonNull(asset) ? asset.getName() : null)
                .assetType(assetType)
                .projectId(img.getProjectId())
                .episodeId(img.getEpisodeId())
                .name(img.getName())
                .imageUrl(img.getImageUrl())
                .sourceType(img.getSourceType())
                .promptText(promptText)
                .descriptionIndex(img.getDescriptionIndex())
                .isUse(img.getIsUse())
                .imageStatus(img.getImageStatus())
                .failReason(img.getFailReason())
                .referenceImages(referenceImages)
                .sortOrder(img.getSortOrder())
                .canSplit(canSplit)
                .build();
    }

    private LambdaQueryWrapper<RightHandRolePropSceneFormImage> detailImageSelectWrapper() {
        return Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                .select(
                        RightHandRolePropSceneFormImage::getId,
                        RightHandRolePropSceneFormImage::getFormId,
                        RightHandRolePropSceneFormImage::getAssetId,
                        RightHandRolePropSceneFormImage::getProjectId,
                        RightHandRolePropSceneFormImage::getEpisodeId,
                        RightHandRolePropSceneFormImage::getName,
                        RightHandRolePropSceneFormImage::getImageUrl,
                        RightHandRolePropSceneFormImage::getSourceType,
                        RightHandRolePropSceneFormImage::getDescriptionIndex,
                        RightHandRolePropSceneFormImage::getReferenceImages,
                        RightHandRolePropSceneFormImage::getSortOrder,
                        RightHandRolePropSceneFormImage::getIsUse,
                        RightHandRolePropSceneFormImage::getImageStatus,
                        RightHandRolePropSceneFormImage::getFailReason,
                        RightHandRolePropSceneFormImage::getIsSplitSource,
                        RightHandRolePropSceneFormImage::getIsSplitChild);
    }

    private List<String> deserializeReferenceImages(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            return OBJECT_MAPPER.readValue(
                    json, OBJECT_MAPPER.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.10",
                    StrUtil.length(json),
                    e.getMessage()));
            return null;
        }
    }

    @Override
    public AssetExtractTaskVO upscaleImage(RpsFormImageUpscaleRequest request, Long userId) {
        UpscaleBillingPlan plan = prepareUpscaleBillingPlan(request, userId, true);
        RightHandRolePropSceneFormImage img = plan.image();
        String effectiveModelCode = plan.modelCode();
        String effectiveResolution = plan.resolution();
        String fullReferenceUrl = plan.referenceUrl();

        String lockKey = buildUpscaleLockKey(request.getImageId());
        Boolean locked = redisCache
                .redisTemplate
                .opsForValue()
                .setIfAbsent(lockKey, "1", UPSCALE_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        if (locked == null || !locked) {
            throw new RuntimeException(
                    Messages.get("error.application_core.media.service.impl.media_generation_service_impl.8"));
        }

        Long taskId = null;
        try {
            RightHandExtractTask task = new RightHandExtractTask();
            task.setProjectId(img.getProjectId());
            task.setEpisodeId(img.getEpisodeId());
            task.setUserId(userId);
            task.setTaskType(TASK_TYPE_IMAGE_UPSCALE);
            task.setModelCode(effectiveModelCode);
            try {
                Map<String, Object> inputMap = new LinkedHashMap<>();
                inputMap.put("imageId", request.getImageId());
                inputMap.put("modelCode", effectiveModelCode);
                inputMap.put("resolution", effectiveResolution);
                inputMap.put("referenceUrl", fullReferenceUrl);
                inputMap.put("rawImageUrl", img.getImageUrl());
                task.setInputSnapshot(OBJECT_MAPPER.writeValueAsString(inputMap));
            } catch (Exception e) {
                task.setInputSnapshot("{\"imageId\":" + request.getImageId() + "}");
            }
            task.setStatus(TASK_STATUS_PENDING);
            task.setTotalCount(0);
            task.setDelFlag(DEL_FLAG_NORMAL);
            task.setCreateTime(DateUtils.getNowDate());
            task.setCreateBy(String.valueOf(userId));
            extractTaskService.save(task);

            taskId = task.getId();
            sendUpscaleMqMessage(taskId, img.getProjectId(), img.getEpisodeId(), userId, effectiveModelCode);

            return AssetExtractTaskVO.builder()
                    .taskId(taskId)
                    .status(TASK_STATUS_PENDING)
                    .build();
        } catch (RuntimeException e) {
            markTaskFailedQuietly(taskId, e.getMessage());
            redisCache.deleteObject(lockKey);
            throw e;
        }
    }

    @Override
    public BillingQuoteVO quoteUpscaleImage(RpsFormImageUpscaleRequest request, Long userId) {
        UpscaleBillingPlan plan = prepareUpscaleBillingPlan(request, userId, false);
        MediaImageGenerateRequest mediaRequest = buildUpscaleMediaRequest(
                plan.image().getProjectId(),
                plan.image().getEpisodeId(),
                userId,
                plan.modelCode(),
                plan.resolution(),
                plan.referenceUrl(),
                null);
        return mediaBillingQuoteService.quoteImage("FORM_IMAGE_UPSCALE", mediaRequest, 1);
    }

    private UpscaleBillingPlan prepareUpscaleBillingPlan(
            RpsFormImageUpscaleRequest request, Long userId, boolean validateRemoteImage) {
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> imgQuery = Wrappers.lambdaQuery();
        imgQuery.eq(RightHandRolePropSceneFormImage::getId, request.getImageId());
        imgQuery.eq(RightHandRolePropSceneFormImage::getUserId, userId);
        imgQuery.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        RightHandRolePropSceneFormImage img = rpsFormImageService.getOne(imgQuery);
        if (Objects.isNull(img)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.11",
                    request.getImageId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.59"));
        }
        if (StrUtil.isBlank(img.getImageUrl())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.12",
                    request.getImageId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.2"));
        }

        String effectiveModelCode = StrUtil.trimToNull(request.getModelCode());
        if (StrUtil.isBlank(effectiveModelCode)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.13",
                    request.getImageId()));
            throw new RuntimeException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.11"));
        }
        validateModelInUpscalePool(effectiveModelCode);
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(effectiveModelCode, FUNC_CODE_IMAGE_UPSCALE, null);
        if (Objects.isNull(modelConfig)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.14",
                    effectiveModelCode));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.1"));
        }

        String effectiveResolution = resolveUpscaleResolution(request.getResolution(), modelConfig, effectiveModelCode);

        String fullReferenceUrl = validateRemoteImage
                ? resolveAccessibleImageUrl(img.getImageUrl(), request.getImageId())
                : mediaUrlResolver.toFullUrl(img.getImageUrl());
        return new UpscaleBillingPlan(img, effectiveModelCode, effectiveResolution, fullReferenceUrl);
    }

    private record UpscaleBillingPlan(
            RightHandRolePropSceneFormImage image, String modelCode, String resolution, String referenceUrl) {}

    private void markTaskFailedQuietly(Long taskId, String errorMessage) {
        if (Objects.isNull(taskId)) {
            return;
        }
        try {
            String safeMsg = StrUtil.isNotBlank(errorMessage) ? errorMessage : "提交失败";
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            update.eq(RightHandExtractTask::getId, taskId);
            update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
            update.set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED);
            update.set(RightHandExtractTask::getErrorMessage, safeMsg)
                    .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(safeMsg));
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            extractTaskService.getBaseMapper().update(null, update);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.15", taskId),
                    ex);
        }
    }

    public static String buildUpscaleLockKey(Long imageId) {
        return UPSCALE_LOCK_PREFIX + imageId;
    }

    public static String normalizeUpscaleAsyncError(Throwable e) {
        String msg = (e != null) ? e.getMessage() : null;
        if (StrUtil.isBlank(msg)) {
            return "生成失败";
        }
        if (msg.contains("图片无效")) return "图片无效";
        if (msg.contains("档位不支持")) return "档位不支持";
        if (msg.contains("模型无效")) return "模型无效";
        if (msg.contains("模型不符")) return "模型不符";
        if (msg.contains("生成超时")) return "生成超时";
        if (msg.contains("生成中断")) return "生成中断";
        if (msg.contains("存储失败")) return "存储失败";
        if (msg.contains("参数异常")) return "参数异常";
        if (msg.contains("任务不存在")) return "任务不存在";
        return "生成失败";
    }

    private void sendUpscaleMqMessage(Long taskId, Long projectId, Long episodeId, Long userId, String modelCode) {
        boolean enqueued = dualModeTaskDispatcher.dispatch(
                taskId,
                projectId,
                episodeId,
                userId,
                modelCode,
                TASK_TYPE_IMAGE_UPSCALE,
                () -> runUpscaleLocally(taskId, userId));
        if (!enqueued) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.16", taskId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.30"));
        }
    }

    private void runUpscaleLocally(Long taskId, Long userId) {
        String dispatchToken = taskQueueService.currentLocalDispatchToken(taskId);
        Long imageId = resolveImageIdFromTask(taskId);
        String lockKey = buildUpscaleLockKey(imageId);

        updateUpscaleStatus(taskId, "PROCESSING", null, null);
        assetExtractService.markTaskProcessing(taskId);

        if (assetExtractService.isTaskCancelled(taskId)) {
            updateUpscaleStatus(taskId, "CANCELLED", "用户取消", null);
            sseManager.sendCancelled(
                    taskId,
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
            assetExtractService.clearCancelFlag(taskId, dispatchToken);
            try {
                redisCache.deleteObject(lockKey);
            } catch (Exception ignore) {
            }
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.17", taskId));
            return;
        }

        sseManager.sendStepProgress(
                taskId,
                "image_upscale",
                20,
                "image_gen",
                Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.21"),
                1,
                1);
        try {
            Map<String, Object> result = doUpscaleImage(taskId, userId);

            if (assetExtractService.isTaskCancelled(taskId)) {
                updateUpscaleStatus(taskId, "CANCELLED", "用户取消", OBJECT_MAPPER.writeValueAsString(result));
                sseManager.sendCancelled(
                        taskId,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.rps_form_image_business_service_impl.18", taskId));
                return;
            }

            updateUpscaleStatus(taskId, "SUCCEEDED", null, OBJECT_MAPPER.writeValueAsString(result));
            sseManager.sendComplete(taskId, result);
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.19",
                    taskId,
                    result.get("imageId")));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.20",
                            taskId,
                            userId),
                    e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult error =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            String msg = StrUtil.sub(
                    StrUtil.blankToDefault(
                            error.getUserMessage(),
                            Messages.get(
                                    "error.application_core.rps.service.impl.rps_form_image_business_service_impl.3")),
                    0,
                    80);
            updateUpscaleStatus(taskId, "FAILED", msg, null);
            sseManager.sendError(taskId, error);
        } finally {
            try {
                redisCache.deleteObject(lockKey);
            } catch (Exception ex) {
                log.warn(
                        Messages.get(
                                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.21",
                                taskId,
                                lockKey),
                        ex);
            }
            try {
                assetExtractService.releaseTaskSlots(taskId, dispatchToken);
            } catch (Exception ex) {
                log.warn(
                        Messages.get(
                                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.22",
                                taskId),
                        ex);
            }
        }
    }

    private void updateUpscaleStatus(Long taskId, String status, String errorMessage, String resultJson) {
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<
                        cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask>
                update = com.baomidou.mybatisplus.core.toolkit.Wrappers.lambdaUpdate();
        update.eq(cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getId, taskId);
        update.in(
                cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getStatus,
                TASK_STATUS_PENDING,
                TASK_STATUS_PROCESSING);
        update.set(cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getStatus, status);
        if (Objects.nonNull(errorMessage)) {
            update.set(
                    cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getErrorMessage,
                    errorMessage);
        }
        if (Objects.nonNull(resultJson)) {
            update.set(
                    cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getResultData,
                    resultJson);
        }
        update.set(
                cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask::getUpdateTime,
                cn.tolim.righthand.communal.utils.DateUtils.getNowDate());
        extractTaskService.update(update);
    }

    private Long resolveImageIdFromTask(Long taskId) {
        try {
            cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask task =
                    extractTaskService.selectRightHandExtractTaskById(taskId);
            if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
                return null;
            }
            Map<String, Object> snapshot = OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
            Object idVal = snapshot.get("imageId");
            return Objects.isNull(idVal) ? null : Long.valueOf(String.valueOf(idVal));
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.23", taskId),
                    e);
            return null;
        }
    }

    private boolean isMqEnabled() {
        try {
            return rocketMqConfigManager.isEnabled();
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.dual_mode_task_dispatcher.1", e.getMessage()));
            return false;
        }
    }

    @Override
    public Map<String, Object> doUpscaleImage(Long taskId, Long userId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task)) {
            throw new RuntimeException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        }

        Map<String, Object> snapshot;
        try {
            snapshot = OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.24", taskId),
                    e);
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.2"));
        }

        Long imageId = Long.valueOf(String.valueOf(snapshot.get("imageId")));
        String modelCode = String.valueOf(snapshot.get("modelCode"));
        String resolution = snapshot.get("resolution") != null ? String.valueOf(snapshot.get("resolution")) : null;
        String referenceUrl = String.valueOf(snapshot.get("referenceUrl"));

        log.info(Messages.get(
                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.25",
                taskId,
                imageId,
                modelCode,
                resolution,
                referenceUrl));

        MediaImageGenerateRequest imageRequest = buildUpscaleMediaRequest(
                task.getProjectId(), task.getEpisodeId(), userId, modelCode, resolution, referenceUrl, taskId);

        MediaTaskResponse imageResponse = mediaGenerationService.generateImage(imageRequest);

        String newImageUrl = resolveUpscaleImageUrl(imageResponse);
        if (StrUtil.isBlank(newImageUrl)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.26", taskId, imageId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
        }

        updateUpscaledImageInTx(imageId, newImageUrl, userId);
        log.info(Messages.get(
                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.27",
                taskId,
                imageId,
                newImageUrl));

        String fullImageUrl = mediaUrlResolver.toFullUrl(newImageUrl);
        Map<String, Object> resultMap = new LinkedHashMap<>();
        resultMap.put("imageId", imageId);
        resultMap.put("imageUrl", fullImageUrl);
        resultMap.put("modelCode", modelCode);
        resultMap.put("resolution", resolution);
        return resultMap;
    }

    private MediaImageGenerateRequest buildUpscaleMediaRequest(
            Long projectId,
            Long episodeId,
            Long userId,
            String modelCode,
            String resolution,
            String referenceUrl,
            Long bizTaskId) {
        MediaImageGenerateRequest imageRequest = new MediaImageGenerateRequest();
        imageRequest.setModelName(modelCode);
        imageRequest.setBusinessFuncCode(FUNC_CODE_IMAGE_UPSCALE);
        imageRequest.setUserId(userId);
        imageRequest.setPrompt(UPSCALE_FALLBACK_PROMPT);
        imageRequest.setReferenceImageUrl(referenceUrl);
        imageRequest.setExpectedImageCount(1);
        imageRequest.setProjectId(projectId);
        imageRequest.setEpisodeId(episodeId);
        Map<String, Object> options = new HashMap<>();
        if (StrUtil.isNotBlank(resolution)) {
            options.put("resolution", resolution);
        }
        options.put("force_single", true);
        imageRequest.setOptions(options);
        imageRequest.setBizTaskId(bizTaskId);
        imageRequest.setBizTaskType(TASK_TYPE_IMAGE_UPSCALE);
        return imageRequest;
    }

    private void updateUpscaledImageInTx(Long imageId, String newImageUrl, Long userId) {
        transactionTemplate.executeWithoutResult(status -> {
            Date now = DateUtils.getNowDate();
            LambdaUpdateWrapper<RightHandRolePropSceneFormImage> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandRolePropSceneFormImage::getId, imageId);
            upd.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
            upd.set(RightHandRolePropSceneFormImage::getImageUrl, newImageUrl);
            upd.set(RightHandRolePropSceneFormImage::getUpdateTime, now);
            upd.set(RightHandRolePropSceneFormImage::getUpdateBy, String.valueOf(userId));
            rpsFormImageService.update(upd);
        });
    }

    private void validateModelInUpscalePool(String modelCode) {
        businessModelResolver.resolve(FUNC_CODE_IMAGE_UPSCALE, modelCode, MODEL_TYPE_IMAGE);
    }

    private String resolveAccessibleImageUrl(String rawImageUrl, Long imageId) {
        if (StrUtil.isBlank(rawImageUrl)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.28", imageId));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.4"));
        }
        String fullUrl = mediaUrlResolver.toFullUrl(rawImageUrl);
        if (StrUtil.isBlank(fullUrl)
                || (!fullUrl.toLowerCase().startsWith("http://")
                        && !fullUrl.toLowerCase().startsWith("https://"))) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.29",
                    imageId,
                    rawImageUrl,
                    fullUrl));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.4"));
        }
        try {
            PublicMediaHttp.validateDestination(fullUrl);
        } catch (java.io.IOException e) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.30", imageId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.4"));
        }
        return fullUrl;
    }

    private String resolveUpscaleResolution(String requestedResolution, AiModelConfigVo modelConfig, String modelCode) {
        List<String> supportedOptions = ModelCapabilityResolver.readOptions(
                ModelCapabilityResolver.parseCapability(modelConfig.getCapabilityJson()),
                ModelCapabilityResolver.KEY_SIZE_OPTIONS);
        boolean supportsResolution = CollectionUtil.isNotEmpty(supportedOptions);

        if (StrUtil.isNotBlank(requestedResolution)) {
            if (!supportsResolution) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.rps_form_image_business_service_impl.31",
                        modelCode,
                        requestedResolution));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.5"));
            }
            String matched = ModelCapabilityResolver.matchOption(supportedOptions, requestedResolution);
            if (Objects.isNull(matched)) {
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.rps_form_image_business_service_impl.32",
                        modelCode,
                        requestedResolution,
                        supportedOptions));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.5"));
            }
            return matched;
        }

        if (!supportsResolution) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.33", modelCode));
            return null;
        }

        String maxResolution = pickHighestResolution(supportedOptions);
        log.info(Messages.get(
                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.34",
                modelCode,
                maxResolution,
                supportedOptions));
        return maxResolution;
    }

    private String pickHighestResolution(List<String> supportedOptions) {
        String highest = null;
        int highestIdx = -1;
        for (String opt : supportedOptions) {
            int idx = RESOLUTION_RANK.indexOf(ModelCapabilityResolver.normalize(opt));
            if (idx > highestIdx) {
                highestIdx = idx;
                highest = opt;
            }
        }
        if (Objects.isNull(highest) && CollectionUtil.isNotEmpty(supportedOptions)) {
            highest = supportedOptions.get(0);
        }
        return highest;
    }

    private String resolveUpscaleImageUrl(MediaTaskResponse imageResponse) {
        if (Objects.isNull(imageResponse)) {
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
        }

        if (Objects.equals(TASK_STATUS_SUCCEEDED, imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.rps_form_image_business_service_impl.35",
                        imageResponse.getTaskId(),
                        imageResponse.getOriginUrl()));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.form_edit_chat_image_service_impl.13"));
            }
            return imageResponse.getOssUrl();
        }

        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.36",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    imageResponse.getErrorMessage()));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (Objects.isNull(mediaTaskId)) {
            log.error(Messages.get("log.application_core.rps.service.impl.rps_form_image_business_service_impl.37"));
            throw new RuntimeException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
        }

        log.info(Messages.get(
                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.38", mediaTaskId));
        long deadline = System.currentTimeMillis() + IMAGE_POLL_TIMEOUT_SECONDS * 1000L;

        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(IMAGE_POLL_INTERVAL_SECONDS * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.6"));
            }

            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.rps_form_image_business_service_impl.39", mediaTaskId));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
            }

            if (Objects.equals(TASK_STATUS_SUCCEEDED, polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn(Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.40",
                            mediaTaskId,
                            polled.getOriginUrl()));
                    continue;
                }
                log.info(Messages.get(
                        "log.application_core.rps.service.impl.rps_form_image_business_service_impl.41",
                        mediaTaskId,
                        polled.getOssUrl()));
                return polled.getOssUrl();
            }
            if ("FAILED".equals(polled.getStatus())) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.rps_form_image_business_service_impl.42",
                        mediaTaskId,
                        polled.getErrorMessage()));
                throw new RuntimeException(
                        Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.3"));
            }
        }

        log.error(Messages.get(
                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.43",
                mediaTaskId,
                IMAGE_POLL_TIMEOUT_SECONDS));
        throw new RuntimeException(
                Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.7"));
    }

    @Override
    public RpsSceneFormImageBatchSplitVO splitSceneImageBatch(Long projectId, List<Long> sourceImageIds, Long userId) {
        BatchOperationResultVO summary = new BatchOperationResultVO();
        List<RpsSceneFormImageSplitVO> results = new ArrayList<>();
        if (CollectionUtil.isEmpty(sourceImageIds)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.44", userId));
            return RpsSceneFormImageBatchSplitVO.builder()
                    .summary(summary.summarize())
                    .results(results)
                    .build();
        }
        validateProjectOwnership(projectId, userId);
        for (Long sourceImageId : sourceImageIds) {
            try {
                RightHandRolePropSceneFormImage probe = rpsFormImageService
                        .list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                                .select(
                                        RightHandRolePropSceneFormImage::getId,
                                        RightHandRolePropSceneFormImage::getProjectId)
                                .eq(RightHandRolePropSceneFormImage::getId, sourceImageId)
                                .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (Objects.isNull(probe)) {
                    summary.addFailure(
                            sourceImageId,
                            Messages.get(
                                    "error.application_core.rps.service.impl.rps_form_image_business_service_impl.8"));
                    continue;
                }
                if (!Objects.equals(probe.getProjectId(), projectId)) {
                    log.info(Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.45",
                            sourceImageId,
                            probe.getProjectId(),
                            projectId));
                    summary.addFailure(
                            sourceImageId,
                            Messages.get("error.application_core.rps.service.impl.rps_business_service_impl.26"));
                    continue;
                }
                RpsSceneFormImageSplitRequest one = new RpsSceneFormImageSplitRequest();
                one.setProjectId(projectId);
                one.setSourceImageId(sourceImageId);
                RpsSceneFormImageSplitVO vo = splitSceneImage(one, userId);
                results.add(vo);
                summary.addSuccess(sourceImageId);
            } catch (RuntimeException e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.46",
                                sourceImageId,
                                userId,
                                e.getMessage()),
                        e);
                summary.addFailure(
                        sourceImageId,
                        TaskErrorPresentation.toUserMessage(
                                e.getMessage(),
                                Messages.get(
                                        "error.application_core.rps.service.impl.rps_form_image_business_service_impl.22")));
            }
        }
        log.info(Messages.get(
                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.47",
                userId,
                projectId,
                sourceImageIds.size(),
                summary.getSuccessIds().size(),
                summary.getFailures().size()));
        return RpsSceneFormImageBatchSplitVO.builder()
                .summary(summary.summarize())
                .results(results)
                .build();
    }

    private void validateProjectOwnership(Long projectId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_business_service_impl.47", projectId, userId));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        RightHandComicProject project = projectService
                .list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(RightHandComicProject::getId)
                        .eq(RightHandComicProject::getId, projectId)
                        .eq(RightHandComicProject::getUserId, userId)
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(project)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_business_service_impl.48", projectId, userId));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.8"));
        }
    }

    @Override
    public RpsSceneFormImageSplitVO splitSceneImage(RpsSceneFormImageSplitRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(userId) || Objects.isNull(request.getSourceImageId())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.48",
                    Objects.nonNull(request),
                    userId));
            throw new ServiceException(Messages.get("error.application_core.common.error.rule.error_rule_service.1"));
        }
        Long sourceImageId = request.getSourceImageId();

        RightHandRolePropSceneFormImage sourceImage = rpsFormImageService
                .list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId,
                                RightHandRolePropSceneFormImage::getFormId,
                                RightHandRolePropSceneFormImage::getAssetId,
                                RightHandRolePropSceneFormImage::getProjectId,
                                RightHandRolePropSceneFormImage::getEpisodeId,
                                RightHandRolePropSceneFormImage::getUserId,
                                RightHandRolePropSceneFormImage::getName,
                                RightHandRolePropSceneFormImage::getImageUrl,
                                RightHandRolePropSceneFormImage::getDelFlag,
                                RightHandRolePropSceneFormImage::getIsSplitSource,
                                RightHandRolePropSceneFormImage::getIsSplitChild)
                        .eq(RightHandRolePropSceneFormImage::getId, sourceImageId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(sourceImage)) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.49",
                    sourceImageId,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.8"));
        }
        Long projectId = sourceImage.getProjectId();
        Long episodeId = sourceImage.getEpisodeId();
        if (Objects.nonNull(sourceImage.getIsSplitChild()) && sourceImage.getIsSplitChild() == 1) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.50", sourceImageId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.9"));
        }
        if (Objects.nonNull(sourceImage.getIsSplitSource()) && sourceImage.getIsSplitSource() == 1) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.51", sourceImageId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.10"));
        }
        if (StrUtil.isBlank(sourceImage.getImageUrl())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.52", sourceImageId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.11"));
        }

        RightHandRolePropScene asset = rpsService
                .list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(
                                RightHandRolePropScene::getId,
                                RightHandRolePropScene::getUserId,
                                RightHandRolePropScene::getAssetType,
                                RightHandRolePropScene::getDelFlag,
                                RightHandRolePropScene::getName)
                        .eq(RightHandRolePropScene::getId, sourceImage.getAssetId())
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(asset)
                || !DEL_FLAG_NORMAL.equals(asset.getDelFlag())
                || !Objects.equals(userId, asset.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.53",
                    sourceImage.getAssetId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.42"));
        }
        if (!ASSET_TYPE_SCENE.equals(asset.getAssetType())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.54",
                    asset.getId(),
                    asset.getAssetType()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.12"));
        }

        RightHandRolePropSceneForm form = rpsFormService
                .list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .select(
                                RightHandRolePropSceneForm::getId,
                                RightHandRolePropSceneForm::getAssetId,
                                RightHandRolePropSceneForm::getUserId,
                                RightHandRolePropSceneForm::getDelFlag,
                                RightHandRolePropSceneForm::getProjectId,
                                RightHandRolePropSceneForm::getEpisodeId,
                                RightHandRolePropSceneForm::getName)
                        .eq(RightHandRolePropSceneForm::getId, sourceImage.getFormId())
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(form)
                || !DEL_FLAG_NORMAL.equals(form.getDelFlag())
                || !Objects.equals(userId, form.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.55",
                    sourceImage.getFormId(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.44"));
        }
        if (!Objects.equals(projectId, form.getProjectId()) || !Objects.equals(episodeId, form.getEpisodeId())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.56",
                    form.getId(),
                    projectId,
                    episodeId,
                    form.getProjectId(),
                    form.getEpisodeId()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_business_service_impl.13"));
        }
        if (!Objects.equals(form.getAssetId(), sourceImage.getAssetId())) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.57",
                    form.getAssetId(),
                    sourceImage.getAssetId()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.63"));
        }

        OssProperties ossProps = Objects.nonNull(ossConfigManager) ? ossConfigManager.getOssProperties() : null;
        Path localSource = resolveLocalSceneSourceFile(sourceImage.getImageUrl());
        byte[] sourceBytes = localSource != null
                ? readLocalImageBytes(localSource, MAX_SOURCE_IMAGE_BYTES, sourceImageId)
                : downloadImageBytes(
                        mediaUrlResolver.toFullUrl(sourceImage.getImageUrl()), MAX_SOURCE_IMAGE_BYTES, sourceImageId);
        List<byte[]> quadrantBytes = cropQuadrants(sourceBytes, sourceImageId);
        List<String> normalizedImageUrls = new ArrayList<>(quadrantBytes.size());
        for (int i = 0; i < quadrantBytes.size(); i++) {
            String uploadedUrl;
            try {
                uploadedUrl = ossTemplate.uploadBytes(quadrantBytes.get(i), "split." + SPLIT_CHILD_IMAGE_FORMAT, null);
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.58",
                                i + 1,
                                sourceImageId,
                                e.getMessage()),
                        e);
                throw new ServiceException(Messages.get(
                        "error.application_core.rps.service.impl.rps_form_image_business_service_impl.13"));
            }
            normalizedImageUrls.add(stripConfiguredDomain(uploadedUrl, ossProps));
        }

        String baseName =
                StrUtil.isNotBlank(sourceImage.getName()) ? sourceImage.getName() : buildFallbackName(asset, form);
        Date now = DateUtils.getNowDate();
        List<String> childImageUrls = normalizedImageUrls;

        List<RightHandRolePropSceneFormImage> children = transactionTemplate.execute(status -> {
            long existingCount = rpsFormImageService.count(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                    .eq(RightHandRolePropSceneFormImage::getFormId, form.getId())
                    .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                    .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL));

            List<RightHandRolePropSceneFormImage> kids = new ArrayList<>(SPLIT_POSITION_LABELS.size());
            for (int i = 0; i < SPLIT_POSITION_LABELS.size(); i++) {
                String label = SPLIT_POSITION_LABELS.get(i);
                RightHandRolePropSceneFormImage child = new RightHandRolePropSceneFormImage();
                child.setFormId(form.getId());
                child.setAssetId(form.getAssetId());
                child.setProjectId(form.getProjectId());
                child.setEpisodeId(form.getEpisodeId());
                child.setUserId(userId);
                child.setName(baseName + "_" + label);
                child.setImageUrl(childImageUrls.get(i));
                child.setSourceType(SPLIT_CHILD_SOURCE_TYPE);
                child.setSortOrder((int) (existingCount + i));
                child.setIsUse(1);
                child.setImageStatus("completed");
                child.setIsSplitSource(0);
                child.setIsSplitChild(1);
                child.setSplitParentImageId(sourceImage.getId());
                child.setDelFlag(DEL_FLAG_NORMAL);
                child.setCreateTime(now);
                child.setCreateBy(String.valueOf(userId));
                child.setUpdateTime(now);
                child.setUpdateBy(String.valueOf(userId));
                kids.add(child);
            }
            if (!rpsFormImageService.saveBatch(kids)) {
                log.error(Messages.get(
                        "log.application_core.rps.service.impl.rps_form_image_business_service_impl.59",
                        sourceImageId,
                        form.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6"));
            }

            LambdaUpdateWrapper<RightHandRolePropSceneFormImage> markSource = Wrappers.lambdaUpdate();
            markSource.eq(RightHandRolePropSceneFormImage::getId, sourceImageId);
            markSource.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
            markSource.eq(RightHandRolePropSceneFormImage::getUserId, userId);
            markSource.eq(RightHandRolePropSceneFormImage::getIsSplitSource, 0);
            markSource.set(RightHandRolePropSceneFormImage::getIsSplitSource, 1);
            markSource.set(RightHandRolePropSceneFormImage::getIsUse, 0);
            markSource.set(RightHandRolePropSceneFormImage::getName, baseName + SPLIT_SOURCE_NAME_SUFFIX);
            markSource.set(RightHandRolePropSceneFormImage::getUpdateTime, now);
            markSource.set(RightHandRolePropSceneFormImage::getUpdateBy, String.valueOf(userId));
            if (!rpsFormImageService.update(markSource)) {
                log.warn(Messages.get(
                        "log.application_core.rps.service.impl.rps_form_image_business_service_impl.60",
                        sourceImageId));
                throw new ServiceException(Messages.get(
                        "error.application_core.rps.service.impl.rps_form_image_business_service_impl.10"));
            }
            return kids;
        });

        List<RpsFormImageDetailVO> childVos = new ArrayList<>(children.size());
        for (int i = 0; i < children.size(); i++) {
            RightHandRolePropSceneFormImage c = children.get(i);
            childVos.add(RpsFormImageDetailVO.builder()
                    .id(c.getId())
                    .formId(c.getFormId())
                    .formName(form.getName())
                    .assetId(c.getAssetId())
                    .assetName(asset.getName())
                    .assetType(asset.getAssetType())
                    .projectId(c.getProjectId())
                    .episodeId(c.getEpisodeId())
                    .name(c.getName())
                    .imageUrl(c.getImageUrl())
                    .sourceType(c.getSourceType())
                    .isUse(c.getIsUse())
                    .imageStatus(c.getImageStatus())
                    .sortOrder(c.getSortOrder())
                    .build());
        }
        log.info(Messages.get(
                "log.application_core.rps.service.impl.rps_form_image_business_service_impl.61",
                sourceImageId,
                form.getId(),
                children.size(),
                baseName));
        return RpsSceneFormImageSplitVO.builder()
                .sourceImageId(sourceImage.getId())
                .assetId(asset.getId())
                .formId(form.getId())
                .children(childVos)
                .build();
    }

    private String buildFallbackName(RightHandRolePropScene asset, RightHandRolePropSceneForm form) {
        if (Objects.nonNull(form) && StrUtil.isNotBlank(form.getName())) {
            return form.getName();
        }
        return Objects.nonNull(asset) && StrUtil.isNotBlank(asset.getName()) ? asset.getName() : "场景";
    }

    private Path resolveLocalSceneSourceFile(String storedUrl) {
        if (!ossTemplate.isLocalFile(storedUrl)) {
            return null;
        }
        try {
            URI uri = URI.create(storedUrl);
            String path = uri.getPath();
            String prefix = Constants.RESOURCE_PREFIX + "/upload/";
            if (uri.getRawQuery() != null
                    || uri.getRawFragment() != null
                    || path == null
                    || !path.startsWith(prefix)
                    || path.contains("..")
                    || path.contains("\\")) {
                throw new ServiceException(Messages.get(
                        "error.application_core.rps.service.impl.rps_form_image_business_service_impl.14"));
            }
            Path base = Paths.get(RightHandAppConfig.getProfile()).toRealPath();
            Path file = base.resolve(path.substring(Constants.RESOURCE_PREFIX.length() + 1))
                    .normalize()
                    .toRealPath();
            if (!file.startsWith(base) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.rps.service.impl.rps_form_image_business_service_impl.14"));
            }
            return file;
        } catch (ServiceException e) {
            throw e;
        } catch (IOException | IllegalArgumentException e) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.15"));
        }
    }

    private byte[] readLocalImageBytes(Path file, long maxBytes, Long sourceImageId) {
        try {
            if (Files.size(file) > maxBytes) {
                throw new ServiceException(Messages.get(
                        "error.application_core.rps.service.impl.rps_form_image_business_service_impl.16"));
            }
            try (InputStream in = Files.newInputStream(file);
                    ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                long total = 0;
                int count;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > maxBytes) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.rps.service.impl.rps_form_image_business_service_impl.16"));
                    }
                    out.write(buffer, 0, count);
                }
                if (total == 0) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.rps.service.impl.rps_form_image_business_service_impl.11"));
                }
                return out.toByteArray();
            }
        } catch (ServiceException e) {
            throw e;
        } catch (IOException e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.62",
                            sourceImageId,
                            e.getMessage()),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.15"));
        }
    }

    private byte[] downloadImageBytes(String fullUrl, long maxBytes, Long sourceImageId) {
        MediaBytesFetcher.Content content =
                MediaBytesFetcher.fetch(fullUrl, Math.toIntExact(maxBytes), DOWNLOAD_TIMEOUT_MS);
        if (content.truncated()) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.63", sourceImageId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.16"));
        }
        if (content.isEmpty()) {
            log.info(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.64", sourceImageId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.17"));
        }
        return content.bytes();
    }

    private List<byte[]> cropQuadrants(byte[] sourceBytes, Long sourceImageId) {
        BufferedImage src;
        try {
            src = ManagedImageIO.read(new ByteArrayInputStream(sourceBytes));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.65",
                            sourceImageId,
                            e.getMessage()),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.18"));
        }
        if (Objects.isNull(src)) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.66", sourceImageId));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.19"));
        }
        int w = src.getWidth();
        int h = src.getHeight();
        if (w < 2 || h < 2) {
            log.error(Messages.get(
                    "log.application_core.rps.service.impl.rps_form_image_business_service_impl.67",
                    sourceImageId,
                    w,
                    h));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.rps_form_image_business_service_impl.20"));
        }
        int halfW = w / 2;
        int halfH = h / 2;
        int[][] regions = {
            {0, 0, halfW, halfH},
            {halfW, 0, w - halfW, halfH},
            {0, halfH, halfW, h - halfH},
            {halfW, halfH, w - halfW, h - halfH}
        };
        List<byte[]> result = new ArrayList<>(regions.length);
        try {
            for (int[] r : regions) {
                BufferedImage sub = new BufferedImage(r[2], r[3], BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = sub.createGraphics();
                g.drawImage(src.getSubimage(r[0], r[1], r[2], r[3]), 0, 0, null);
                g.dispose();
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                if (!ManagedImageIO.write(sub, SPLIT_CHILD_IMAGE_FORMAT, baos)) {
                    log.error(Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.68",
                            sourceImageId,
                            SPLIT_CHILD_IMAGE_FORMAT));
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_image_split_service_impl.5"));
                }
                result.add(baos.toByteArray());
            }
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.service.impl.rps_form_image_business_service_impl.69",
                            sourceImageId,
                            e.getMessage()),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_image_split_service_impl.5"));
        }
        return result;
    }

    private String stripConfiguredDomain(String url, OssProperties properties) {
        if (StrUtil.isBlank(url)) {
            return url;
        }
        String lower = url.toLowerCase();
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return url;
        }
        if (Objects.isNull(properties)) {
            return url;
        }
        String cdnDomain = stripTrailingSlash(properties.getCdnDomain());
        if (StrUtil.isNotBlank(cdnDomain) && url.startsWith(cdnDomain)) {
            String rest = url.substring(cdnDomain.length());
            return rest.startsWith("/") ? rest : "/" + rest;
        }
        String localDomain = stripTrailingSlash(properties.getLocalDomain());
        if (StrUtil.isNotBlank(localDomain) && url.startsWith(localDomain)) {
            String rest = url.substring(localDomain.length());
            return rest.startsWith("/") ? rest : "/" + rest;
        }
        return url;
    }

    private String stripTrailingSlash(String domain) {
        if (StrUtil.isBlank(domain)) {
            return domain;
        }
        return domain.endsWith("/") ? domain.substring(0, domain.length() - 1) : domain;
    }
}

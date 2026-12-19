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
            log.info("图片创建失败，来源类型错误: sourceType={}", sourceType);
            throw new RuntimeException("来源类型错误");
        }

        LambdaQueryWrapper<RightHandRolePropSceneForm> formQuery = Wrappers.lambdaQuery();
        formQuery.eq(RightHandRolePropSceneForm::getId, request.getFormId());
        formQuery.eq(RightHandRolePropSceneForm::getUserId, userId);
        formQuery.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        RightHandRolePropSceneForm form = rpsFormService.getOne(formQuery);
        if (Objects.isNull(form)) {
            log.info("图片创建失败，形态不存在: formId={}", request.getFormId());
            throw new RuntimeException("形态不存在");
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
            log.info("图片删除失败，不存在或不属于当前用户: imageId={}", imageId);
            throw new RuntimeException("图片不存在");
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
            log.info(
                    "引用即启用: projectId={}, userId={}, 启用图数={}, ids={}",
                    plan.projectId(),
                    userId,
                    orderedIds.size(),
                    orderedIds);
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
            log.info("图片编辑失败，不存在或不属于当前用户: imageId={}", request.getImageId());
            throw new RuntimeException("图片不存在");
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
                    log.error("图片编辑失败，参考图序列化失败: imageId={}, err={}", request.getImageId(), e.getMessage());
                    throw new RuntimeException("参考图异常");
                }
            }
            upd.set(RightHandRolePropSceneFormImage::getReferenceImages, json);
            anyField = true;
        }
        if (!anyField) {
            log.info("图片编辑失败，未提供任何可更新字段: imageId={}", request.getImageId());
            throw new RuntimeException("更新内容不存在");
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
            log.info("图片列表查询失败，参数为空: userId={}", userId);
            throw new RuntimeException("参数缺失");
        }
        if (Objects.isNull(request.getFormId()) && StrUtil.isBlank(request.getAssetType())) {
            log.info("图片列表查询失败，formId 与 assetType 必须至少传一个: userId={}", userId);
            throw new RuntimeException("参数缺失");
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
            log.warn("reference_images 解析失败: jsonLen={}, err={}", StrUtil.length(json), e.getMessage());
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
            throw new RuntimeException("任务处理中");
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
            log.info("高清任务提交失败，图片不存在或不属于当前用户: imageId={}", request.getImageId());
            throw new RuntimeException("图片不存在");
        }
        if (StrUtil.isBlank(img.getImageUrl())) {
            log.info("高清任务提交失败，图片URL为空: imageId={}", request.getImageId());
            throw new RuntimeException("图片无内容");
        }

        String effectiveModelCode = StrUtil.trimToNull(request.getModelCode());
        if (StrUtil.isBlank(effectiveModelCode)) {
            log.info("高清任务提交失败，未传模型: imageId={}", request.getImageId());
            throw new RuntimeException("请选择模型");
        }
        validateModelInUpscalePool(effectiveModelCode);
        AiModelConfigVo modelConfig =
                aiModelConfigService.selectForBusiness(effectiveModelCode, FUNC_CODE_IMAGE_UPSCALE, null);
        if (Objects.isNull(modelConfig)) {
            log.error("高清任务提交失败，模型不存在: modelCode={}", effectiveModelCode);
            throw new RuntimeException("模型无效");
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
            log.error("标记任务FAILED失败: taskId={}", taskId, ex);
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
            log.error("高清任务入队失败(可能已取消/推进): taskId={}", taskId);
            throw new RuntimeException("任务提交失败");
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
            sseManager.sendCancelled(taskId, "用户取消");
            assetExtractService.clearCancelFlag(taskId, dispatchToken);
            try {
                redisCache.deleteObject(lockKey);
            } catch (Exception ignore) {
            }
            log.info("本地高清任务执行前检测到取消: taskId={}", taskId);
            return;
        }

        sseManager.sendStepProgress(taskId, "image_upscale", 20, "image_gen", "正在进行图片高清处理...", 1, 1);
        try {
            Map<String, Object> result = doUpscaleImage(taskId, userId);

            if (assetExtractService.isTaskCancelled(taskId)) {
                updateUpscaleStatus(taskId, "CANCELLED", "用户取消", OBJECT_MAPPER.writeValueAsString(result));
                sseManager.sendCancelled(taskId, "用户取消");
                assetExtractService.clearCancelFlag(taskId, dispatchToken);
                log.info("本地高清任务执行后检测到取消(resultData已保留): taskId={}", taskId);
                return;
            }

            updateUpscaleStatus(taskId, "SUCCEEDED", null, OBJECT_MAPPER.writeValueAsString(result));
            sseManager.sendComplete(taskId, result);
            log.info("本地高清完成: taskId={}, imageId={}", taskId, result.get("imageId"));
        } catch (Exception e) {
            log.error("本地高清失败: taskId={}, userId={}", taskId, userId, e);
            cn.tolim.righthand.application.core.common.error.TaskErrorResult error =
                    cn.tolim.righthand.application.core.common.error.ErrorNormalizer.normalize(e);
            String msg = StrUtil.sub(StrUtil.blankToDefault(error.getUserMessage(), "生成失败"), 0, 80);
            updateUpscaleStatus(taskId, "FAILED", msg, null);
            sseManager.sendError(taskId, error);
        } finally {
            try {
                redisCache.deleteObject(lockKey);
            } catch (Exception ex) {
                log.warn("本地高清释放防重锁失败: taskId={}, lockKey={}", taskId, lockKey, ex);
            }
            try {
                assetExtractService.releaseTaskSlots(taskId, dispatchToken);
            } catch (Exception ex) {
                log.warn("本地高清释放名额异常(不影响业务): taskId={}", taskId, ex);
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
            log.warn("本地高清解析 imageId 失败: taskId={}", taskId, e);
            return null;
        }
    }

    private boolean isMqEnabled() {
        try {
            return rocketMqConfigManager.isEnabled();
        } catch (Exception e) {
            log.warn("读取MQ配置失败，默认走本地模式: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public Map<String, Object> doUpscaleImage(Long taskId, Long userId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task)) {
            throw new RuntimeException("任务不存在");
        }

        Map<String, Object> snapshot;
        try {
            snapshot = OBJECT_MAPPER.readValue(task.getInputSnapshot(), Map.class);
        } catch (Exception e) {
            log.error("解析高清任务inputSnapshot失败: taskId={}", taskId, e);
            throw new RuntimeException("参数异常");
        }

        Long imageId = Long.valueOf(String.valueOf(snapshot.get("imageId")));
        String modelCode = String.valueOf(snapshot.get("modelCode"));
        String resolution = snapshot.get("resolution") != null ? String.valueOf(snapshot.get("resolution")) : null;
        String referenceUrl = String.valueOf(snapshot.get("referenceUrl"));

        log.info(
                "高清MQ消费开始: taskId={}, imageId={}, modelCode={}, resolution={}, refUrl={}",
                taskId,
                imageId,
                modelCode,
                resolution,
                referenceUrl);

        MediaImageGenerateRequest imageRequest = buildUpscaleMediaRequest(
                task.getProjectId(), task.getEpisodeId(), userId, modelCode, resolution, referenceUrl, taskId);

        MediaTaskResponse imageResponse = mediaGenerationService.generateImage(imageRequest);

        String newImageUrl = resolveUpscaleImageUrl(imageResponse);
        if (StrUtil.isBlank(newImageUrl)) {
            log.error("高清生成失败，结果URL为空: taskId={}, imageId={}", taskId, imageId);
            throw new RuntimeException("生成失败");
        }

        updateUpscaledImageInTx(imageId, newImageUrl, userId);
        log.info("高清生成完成，已覆盖原图: taskId={}, imageId={}, newUrl={}", taskId, imageId, newImageUrl);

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
            log.error("参考图URL为空，无法解析: imageId={}", imageId);
            throw new RuntimeException("图片无效");
        }
        String fullUrl = mediaUrlResolver.toFullUrl(rawImageUrl);
        if (StrUtil.isBlank(fullUrl)
                || (!fullUrl.toLowerCase().startsWith("http://")
                        && !fullUrl.toLowerCase().startsWith("https://"))) {
            log.error("参考图URL解析后仍非完整URL，可能域名未配置: imageId={}, rawUrl={}, resolved={}", imageId, rawImageUrl, fullUrl);
            throw new RuntimeException("图片无效");
        }
        try {
            PublicMediaHttp.validateDestination(fullUrl);
        } catch (java.io.IOException e) {
            log.info("高清源图地址不可访问, imageId={}", imageId);
            throw new ServiceException("图片地址不可用");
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
                log.info("模型无已知分辨率支持范围，无法校验前端传值，拒绝: modelCode={}, resolution={}", modelCode, requestedResolution);
                throw new RuntimeException("档位不支持");
            }
            String matched = ModelCapabilityResolver.matchOption(supportedOptions, requestedResolution);
            if (Objects.isNull(matched)) {
                log.info(
                        "前端传入 resolution 不在模型支持范围: modelCode={}, requested={}, supported={}",
                        modelCode,
                        requestedResolution,
                        supportedOptions);
                throw new RuntimeException("档位不支持");
            }
            return matched;
        }

        if (!supportsResolution) {
            log.info("模型不支持分辨率参数，由模型按自身默认最高能力执行: modelCode={}", modelCode);
            return null;
        }

        String maxResolution = pickHighestResolution(supportedOptions);
        log.info(
                "前端未传 resolution，自动取模型最高档位: modelCode={}, resolution={}, supported={}",
                modelCode,
                maxResolution,
                supportedOptions);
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
            throw new RuntimeException("生成失败");
        }

        if (Objects.equals(TASK_STATUS_SUCCEEDED, imageResponse.getStatus())) {
            if (StrUtil.isBlank(imageResponse.getOssUrl())) {
                log.error(
                        "高清同步成功但 ossUrl 为空: mediaTaskId={}, originUrl={}",
                        imageResponse.getTaskId(),
                        imageResponse.getOriginUrl());
                throw new RuntimeException("存储失败");
            }
            return imageResponse.getOssUrl();
        }

        if (!IMAGE_IN_PROGRESS_STATUSES.contains(imageResponse.getStatus())) {
            log.error(
                    "高清生成终态失败: mediaTaskId={}, status={}, error={}",
                    imageResponse.getTaskId(),
                    imageResponse.getStatus(),
                    imageResponse.getErrorMessage());
            throw new RuntimeException("生成失败");
        }

        Long mediaTaskId = imageResponse.getTaskId();
        if (Objects.isNull(mediaTaskId)) {
            log.error("异步高清任务缺少 taskId, 无法轮询");
            throw new RuntimeException("生成失败");
        }

        log.info("高清图异步生成中, 开始轮询: mediaTaskId={}", mediaTaskId);
        long deadline = System.currentTimeMillis() + IMAGE_POLL_TIMEOUT_SECONDS * 1000L;

        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(IMAGE_POLL_INTERVAL_SECONDS * 1000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("生成中断");
            }

            MediaTaskResponse polled = mediaGenerationService.queryTaskRefresh(mediaTaskId);
            if (Objects.isNull(polled)) {
                log.error("轮询高清任务返回空: mediaTaskId={}", mediaTaskId);
                throw new RuntimeException("生成失败");
            }

            if (Objects.equals(TASK_STATUS_SUCCEEDED, polled.getStatus())) {
                if (StrUtil.isBlank(polled.getOssUrl())) {
                    log.warn(
                            "异步高清成功但 ossUrl 暂空，等待下一轮持久化: mediaTaskId={}, originUrl={}",
                            mediaTaskId,
                            polled.getOriginUrl());
                    continue;
                }
                log.info("高清图异步生成完成: mediaTaskId={}, url={}", mediaTaskId, polled.getOssUrl());
                return polled.getOssUrl();
            }
            if ("FAILED".equals(polled.getStatus())) {
                log.error("异步高清生成失败: mediaTaskId={}, error={}", mediaTaskId, polled.getErrorMessage());
                throw new RuntimeException("生成失败");
            }
        }

        log.error("异步高清生成超时: mediaTaskId={}, timeout={}s", mediaTaskId, IMAGE_POLL_TIMEOUT_SECONDS);
        throw new RuntimeException("生成超时");
    }

    @Override
    public RpsSceneFormImageBatchSplitVO splitSceneImageBatch(Long projectId, List<Long> sourceImageIds, Long userId) {
        BatchOperationResultVO summary = new BatchOperationResultVO();
        List<RpsSceneFormImageSplitVO> results = new ArrayList<>();
        if (CollectionUtil.isEmpty(sourceImageIds)) {
            log.info("场景批量拆分：入参为空, userId={}", userId);
            return RpsSceneFormImageBatchSplitVO.builder()
                    .summary(summary.summarize())
                    .results(results)
                    .build();
        }
        validateProjectOwnership(projectId, userId);
        for (Long sourceImageId : sourceImageIds) {
            try {
                RightHandRolePropSceneFormImage probe = rpsFormImageService.getOne(
                        Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                                .select(
                                        RightHandRolePropSceneFormImage::getId,
                                        RightHandRolePropSceneFormImage::getProjectId)
                                .eq(RightHandRolePropSceneFormImage::getId, sourceImageId)
                                .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                                .last("LIMIT 1"),
                        false);
                if (Objects.isNull(probe)) {
                    summary.addFailure(sourceImageId, "源图不存在");
                    continue;
                }
                if (!Objects.equals(probe.getProjectId(), projectId)) {
                    log.info(
                            "场景批量拆分-项目不匹配: sourceImageId={}, imgProjectId={}, reqProjectId={}",
                            sourceImageId,
                            probe.getProjectId(),
                            projectId);
                    summary.addFailure(sourceImageId, "项目不匹配");
                    continue;
                }
                RpsSceneFormImageSplitRequest one = new RpsSceneFormImageSplitRequest();
                one.setProjectId(projectId);
                one.setSourceImageId(sourceImageId);
                RpsSceneFormImageSplitVO vo = splitSceneImage(one, userId);
                results.add(vo);
                summary.addSuccess(sourceImageId);
            } catch (RuntimeException e) {
                log.error("场景批量拆分-单张失败: sourceImageId={}, userId={}, err={}", sourceImageId, userId, e.getMessage(), e);
                summary.addFailure(sourceImageId, TaskErrorPresentation.toUserMessage(e.getMessage(), "拆分失败"));
            }
        }
        log.info(
                "场景批量拆分完成: userId={}, projectId={}, total={}, success={}, fail={}",
                userId,
                projectId,
                sourceImageIds.size(),
                summary.getSuccessIds().size(),
                summary.getFailures().size());
        return RpsSceneFormImageBatchSplitVO.builder()
                .summary(summary.summarize())
                .results(results)
                .build();
    }

    private void validateProjectOwnership(Long projectId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            log.info("项目范围校验失败：参数缺失, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("参数缺失");
        }
        RightHandComicProject project = projectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                .select(RightHandComicProject::getId)
                .eq(RightHandComicProject::getId, projectId)
                .eq(RightHandComicProject::getUserId, userId)
                .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                .last("LIMIT 1"));
        if (Objects.isNull(project)) {
            log.info("项目范围校验失败：项目不存在或不属于当前用户, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("项目不存在或无权限操作");
        }
    }

    @Override
    public RpsSceneFormImageSplitVO splitSceneImage(RpsSceneFormImageSplitRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(userId) || Objects.isNull(request.getSourceImageId())) {
            log.info("场景拆分失败：参数缺失, hasReq={}, userId={}", Objects.nonNull(request), userId);
            throw new ServiceException("参数缺失");
        }
        Long sourceImageId = request.getSourceImageId();

        RightHandRolePropSceneFormImage sourceImage = rpsFormImageService.getOne(
                Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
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
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(sourceImage)) {
            log.info("场景拆分失败：源图不存在或不属于当前用户, sourceImageId={}, userId={}", sourceImageId, userId);
            throw new ServiceException("源图不存在");
        }
        Long projectId = sourceImage.getProjectId();
        Long episodeId = sourceImage.getEpisodeId();
        if (Objects.nonNull(sourceImage.getIsSplitChild()) && sourceImage.getIsSplitChild() == 1) {
            log.info("场景拆分失败：源图本身是拆分产物，不可再拆, sourceImageId={}", sourceImageId);
            throw new ServiceException("子图不可拆分");
        }
        if (Objects.nonNull(sourceImage.getIsSplitSource()) && sourceImage.getIsSplitSource() == 1) {
            log.info("场景拆分失败：源图已被拆分, sourceImageId={}", sourceImageId);
            throw new ServiceException("内容已拆分");
        }
        if (StrUtil.isBlank(sourceImage.getImageUrl())) {
            log.info("场景拆分失败：源图URL为空, sourceImageId={}", sourceImageId);
            throw new ServiceException("源图无内容");
        }

        RightHandRolePropScene asset = rpsService.getOne(
                Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(
                                RightHandRolePropScene::getId,
                                RightHandRolePropScene::getUserId,
                                RightHandRolePropScene::getAssetType,
                                RightHandRolePropScene::getDelFlag,
                                RightHandRolePropScene::getName)
                        .eq(RightHandRolePropScene::getId, sourceImage.getAssetId())
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(asset)
                || !DEL_FLAG_NORMAL.equals(asset.getDelFlag())
                || !Objects.equals(userId, asset.getUserId())) {
            log.info("场景拆分失败：主资产不存在或不属于当前用户, assetId={}, userId={}", sourceImage.getAssetId(), userId);
            throw new ServiceException("资产不存在");
        }
        if (!ASSET_TYPE_SCENE.equals(asset.getAssetType())) {
            log.info("场景拆分失败：仅场景可拆分, assetId={}, assetType={}", asset.getId(), asset.getAssetType());
            throw new ServiceException("仅场景可拆");
        }

        RightHandRolePropSceneForm form = rpsFormService.getOne(
                Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .select(
                                RightHandRolePropSceneForm::getId,
                                RightHandRolePropSceneForm::getAssetId,
                                RightHandRolePropSceneForm::getUserId,
                                RightHandRolePropSceneForm::getDelFlag,
                                RightHandRolePropSceneForm::getProjectId,
                                RightHandRolePropSceneForm::getEpisodeId,
                                RightHandRolePropSceneForm::getName)
                        .eq(RightHandRolePropSceneForm::getId, sourceImage.getFormId())
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(form)
                || !DEL_FLAG_NORMAL.equals(form.getDelFlag())
                || !Objects.equals(userId, form.getUserId())) {
            log.info("场景拆分失败：形态不存在或不属于当前用户, formId={}, userId={}", sourceImage.getFormId(), userId);
            throw new ServiceException("形态不存在");
        }
        if (!Objects.equals(projectId, form.getProjectId()) || !Objects.equals(episodeId, form.getEpisodeId())) {
            log.info(
                    "场景拆分失败：形态项目/剧集不匹配, formId={}, reqProjectId={}, reqEpisodeId={}, "
                            + "formProjectId={}, formEpisodeId={}",
                    form.getId(),
                    projectId,
                    episodeId,
                    form.getProjectId(),
                    form.getEpisodeId());
            throw new ServiceException("形态数据异常");
        }
        if (!Objects.equals(form.getAssetId(), sourceImage.getAssetId())) {
            log.info(
                    "场景拆分失败：形态主资产与源图主资产不匹配, formAssetId={}, imageAssetId={}",
                    form.getAssetId(),
                    sourceImage.getAssetId());
            throw new ServiceException("数据异常");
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
                log.error("场景拆分失败：第{}张子图上传失败, sourceImageId={}, err={}", i + 1, sourceImageId, e.getMessage(), e);
                throw new ServiceException("上传失败，请重试");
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
                log.error("场景拆分入库失败：saveBatch 返回 false, sourceImageId={}, formId={}", sourceImageId, form.getId());
                throw new ServiceException("保存失败，请重试");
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
                log.warn("场景拆分标记源图失败（可能被并发已标记）: sourceImageId={}", sourceImageId);
                throw new ServiceException("内容已拆分");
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
        log.info(
                "场景拆分完成: sourceImageId={}, formId={}, 新增子图={}, baseName={}",
                sourceImageId,
                form.getId(),
                children.size(),
                baseName);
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
                throw new ServiceException("源图路径无效");
            }
            Path base = Paths.get(RightHandAppConfig.getProfile()).toRealPath();
            Path file = base.resolve(path.substring(Constants.RESOURCE_PREFIX.length() + 1))
                    .normalize()
                    .toRealPath();
            if (!file.startsWith(base) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                throw new ServiceException("源图路径无效");
            }
            return file;
        } catch (ServiceException e) {
            throw e;
        } catch (IOException | IllegalArgumentException e) {
            throw new ServiceException("源图读取失败");
        }
    }

    private byte[] readLocalImageBytes(Path file, long maxBytes, Long sourceImageId) {
        try {
            if (Files.size(file) > maxBytes) {
                throw new ServiceException("源图过大");
            }
            try (InputStream in = Files.newInputStream(file);
                    ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                long total = 0;
                int count;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > maxBytes) {
                        throw new ServiceException("源图过大");
                    }
                    out.write(buffer, 0, count);
                }
                if (total == 0) {
                    throw new ServiceException("源图无内容");
                }
                return out.toByteArray();
            }
        } catch (ServiceException e) {
            throw e;
        } catch (IOException e) {
            log.error("场景拆分失败：读取本地源图异常, sourceImageId={}, err={}", sourceImageId, e.getMessage(), e);
            throw new ServiceException("源图读取失败");
        }
    }

    private byte[] downloadImageBytes(String fullUrl, long maxBytes, Long sourceImageId) {
        MediaBytesFetcher.Content content =
                MediaBytesFetcher.fetch(fullUrl, Math.toIntExact(maxBytes), DOWNLOAD_TIMEOUT_MS);
        if (content.truncated()) {
            log.info("场景拆分源图超过大小上限, sourceImageId={}", sourceImageId);
            throw new ServiceException("源图过大");
        }
        if (content.isEmpty()) {
            log.info("场景拆分源图无法下载, sourceImageId={}", sourceImageId);
            throw new ServiceException("源图下载失败");
        }
        return content.bytes();
    }

    private List<byte[]> cropQuadrants(byte[] sourceBytes, Long sourceImageId) {
        BufferedImage src;
        try {
            src = ManagedImageIO.read(new ByteArrayInputStream(sourceBytes));
        } catch (Exception e) {
            log.error("场景拆分失败：源图解码异常, sourceImageId={}, err={}", sourceImageId, e.getMessage(), e);
            throw new ServiceException("源图解析失败");
        }
        if (Objects.isNull(src)) {
            log.error("场景拆分失败：源图无法解码为图片, sourceImageId={}", sourceImageId);
            throw new ServiceException("源图格式有误");
        }
        int w = src.getWidth();
        int h = src.getHeight();
        if (w < 2 || h < 2) {
            log.error("场景拆分失败：源图尺寸过小无法四等分, sourceImageId={}, w={}, h={}", sourceImageId, w, h);
            throw new ServiceException("源图过小");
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
                    log.error(
                            "场景拆分失败：子图编码无可用 writer, sourceImageId={}, format={}",
                            sourceImageId,
                            SPLIT_CHILD_IMAGE_FORMAT);
                    throw new ServiceException("切图失败，请重试");
                }
                result.add(baos.toByteArray());
            }
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("场景拆分失败：切图异常, sourceImageId={}, err={}", sourceImageId, e.getMessage(), e);
            throw new ServiceException("切图失败，请重试");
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

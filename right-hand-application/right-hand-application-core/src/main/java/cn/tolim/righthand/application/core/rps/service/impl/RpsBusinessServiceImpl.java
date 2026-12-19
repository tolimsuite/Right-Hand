package cn.tolim.righthand.application.core.rps.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.vo.BatchOperationResultVO;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.platform.service.IRightHandPromptLibService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandScenePlotService;
import cn.tolim.righthand.application.core.platform.service.IStoryboardSceneSnapshotService;
import cn.tolim.righthand.application.core.rps.dto.RpsCreateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsDeleteRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormCreateRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsFormListRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsQueryRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsUpdateFormRequest;
import cn.tolim.righthand.application.core.rps.dto.RpsUpdateMainRequest;
import cn.tolim.righthand.application.core.rps.service.IFormImageSelectionService;
import cn.tolim.righthand.application.core.rps.service.IRpsBusinessService;
import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import cn.tolim.righthand.application.core.rps.vo.RpsFormImageVO;
import cn.tolim.righthand.application.core.rps.vo.RpsFormVO;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class RpsBusinessServiceImpl implements IRpsBusinessService {
    private static final String DEL_FLAG_DELETED = "2";
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String PROJECT_TYPE_MOVIE = "movie";
    private static final String PROJECT_TYPE_SERIES = "series";
    private static final List<String> MAIN_ASSET_TYPES = Arrays.asList("scene", "character", "prop");
    private static final List<String> SOURCE_TYPES = Arrays.asList("upload", "official", "ai");
    private static final List<String> UPLOAD_OFFICIAL_TYPES = Arrays.asList("upload", "official");
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String ASSET_TYPE_SCENE = "scene";
    private static final String ASSET_TYPE_PROP = "prop";
    private static final String INITIAL_FORM_CHANGE_REASON = "初始形象";
    private static final String VISUAL_DESC_STATUS_PENDING = "pending";
    private static final String VISUAL_DESC_STATUS_COMPLETED = "completed";

    @Autowired
    private IRightHandRolePropSceneService rpsService;

    @Lazy
    @Autowired
    private IRpsBusinessService self;

    @Autowired
    private IRightHandRolePropSceneFormService rpsFormService;

    @Autowired
    private IRightHandRolePropSceneFormImageService rpsFormImageService;

    @Autowired
    private IFormImageSelectionService formImageSelectionService;

    @Autowired
    private cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService mediaOssCleanupService;

    @Autowired
    private IRightHandScenePlotService scenePlotService;

    @Autowired
    private IRightHandComicProjectService projectService;

    @Autowired
    private IRightHandComicEpisodeService episodeService;

    @Autowired
    private IRightHandComicScriptService scriptService;

    @Autowired
    private IMediaGenerationService mediaGenerationService;

    @Autowired
    private IRightHandPromptLibService promptLibService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.voice.service.IRoleVoiceBindingBusinessService
            roleVoiceBindingBusinessService;

    @Autowired
    private cn.tolim.righthand.application.core.rps.voice.service.IRoleVoiceAutoBindService roleVoiceAutoBindService;

    @Autowired
    private IStoryboardSceneSnapshotService storyboardSceneSnapshotService;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String CREATE_SOURCE_MANUAL = "manual";
    private static final String CREATE_SOURCE_AUTO = "auto";

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RpsAssetVO createAsset(RpsCreateRequest request, Long userId) {
        validateMainAssetType(request.getAssetType());

        RightHandComicProject project = projectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                .eq(RightHandComicProject::getId, request.getProjectId())
                .eq(RightHandComicProject::getUserId, userId)
                .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                .last("FOR UPDATE"));
        if (Objects.isNull(project)
                || !DEL_FLAG_NORMAL.equals(project.getDelFlag())
                || !Objects.equals(project.getUserId(), userId)) {
            log.info("资产创建失败，项目不存在或无权访问: projectId={}, userId={}", request.getProjectId(), userId);
            throw new RuntimeException("项目不存在");
        }

        if (StrUtil.isBlank(request.getName())) {
            log.info("手动创建资产失败：name为空, userId={}", userId);
            throw new RuntimeException("名称不能为空");
        }

        RightHandRolePropScene entity = new RightHandRolePropScene();
        entity.setProjectId(request.getProjectId());
        entity.setUserId(userId);
        entity.setAssetType(request.getAssetType());
        entity.setCreateSource(CREATE_SOURCE_MANUAL);
        entity.setName(request.getName());
        if (StrUtil.isNotBlank(request.getAliasesName())) {
            entity.setAliasesName(request.getAliasesName());
        }
        entity.setDelFlag(DEL_FLAG_NORMAL);
        entity.setCreateTime(DateUtils.getNowDate());
        entity.setCreateBy(String.valueOf(userId));

        if (Objects.equals(PROJECT_TYPE_MOVIE, project.getProjectType())) {
            entity.setEpisodeId(0L);
        } else if (Objects.equals(PROJECT_TYPE_SERIES, project.getProjectType())) {
            Long episodeId = request.getEpisodeId();
            if (Objects.isNull(episodeId)) {
                log.info("资产创建失败，剧集模式下剧集ID不能为空: projectId={}", request.getProjectId());
                throw new RuntimeException("剧集ID不能为空");
            }
            RightHandComicEpisode episode = episodeService.selectRightHandComicEpisodeById(episodeId);
            if (Objects.isNull(episode)) {
                log.info("资产创建失败，剧集不存在: episodeId={}", episodeId);
                throw new RuntimeException("剧集不存在");
            }
            if (!Objects.equals(episode.getProjectId(), request.getProjectId())) {
                log.info("资产创建失败，剧集与项目不匹配: projectId={}, episodeId={}", request.getProjectId(), episodeId);
                throw new RuntimeException("剧集与项目不匹配");
            }
            if (!Objects.equals(episode.getUserId(), userId)) {
                log.info("资产创建失败，剧集不属于当前用户: episodeId={}, userId={}", episodeId, userId);
                throw new RuntimeException("剧集不存在");
            }
            entity.setEpisodeId(episodeId);
        } else {
            log.info("资产创建失败，未知项目类型: projectType={}", project.getProjectType());
            throw new RuntimeException("项目类型异常");
        }

        rpsService.save(entity);

        RightHandRolePropSceneForm initialForm = createInitialManualFormForAsset(entity, userId);
        List<RpsFormVO> formVOs = new ArrayList<>();
        formVOs.add(convertToFormVO(initialForm, entity.getAssetType()));
        return convertToAssetVO(entity, formVOs);
    }

    private RightHandRolePropSceneForm createInitialManualFormForAsset(RightHandRolePropScene asset, Long userId) {
        RightHandRolePropSceneForm form = new RightHandRolePropSceneForm();
        form.setAssetId(asset.getId());
        form.setProjectId(asset.getProjectId());
        form.setEpisodeId(asset.getEpisodeId());
        form.setUserId(userId);
        form.setName(asset.getName());
        form.setChangeReason(INITIAL_FORM_CHANGE_REASON);
        form.setCreateSource(CREATE_SOURCE_MANUAL);
        form.setVisualDescStatus(VISUAL_DESC_STATUS_PENDING);
        form.setDelFlag(DEL_FLAG_NORMAL);
        form.setCreateTime(DateUtils.getNowDate());
        form.setCreateBy(String.valueOf(userId));
        rpsFormService.save(form);
        return form;
    }

    private RightHandRolePropSceneForm createInitialFormForAsset(RightHandRolePropScene asset, Long userId) {
        RightHandRolePropSceneForm form = new RightHandRolePropSceneForm();
        form.setAssetId(asset.getId());
        form.setProjectId(asset.getProjectId());
        form.setEpisodeId(asset.getEpisodeId());
        form.setUserId(userId);
        form.setName(asset.getName());
        form.setChangeReason(INITIAL_FORM_CHANGE_REASON);
        form.setCreateSource(CREATE_SOURCE_AUTO);
        String promptText = buildInitialFormPromptText(asset);
        form.setPromptText(promptText);
        form.setVisualDescStatus(
                StrUtil.isNotBlank(promptText) ? VISUAL_DESC_STATUS_COMPLETED : VISUAL_DESC_STATUS_PENDING);
        form.setDelFlag(DEL_FLAG_NORMAL);
        form.setCreateTime(DateUtils.getNowDate());
        form.setCreateBy(String.valueOf(userId));
        rpsFormService.save(form);
        return form;
    }

    private String buildInitialFormPromptText(RightHandRolePropScene asset) {
        if (Objects.isNull(asset) || StrUtil.isBlank(asset.getAssetType())) {
            return null;
        }
        if (Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType())) {
            return buildStructuredCharacterPromptText(asset, INITIAL_FORM_CHANGE_REASON);
        }
        if (Objects.equals(ASSET_TYPE_SCENE, asset.getAssetType())) {
            return buildStructuredScenePromptText(asset, INITIAL_FORM_CHANGE_REASON);
        }
        if (Objects.equals(ASSET_TYPE_PROP, asset.getAssetType())) {
            return buildStructuredPropPromptText(asset, INITIAL_FORM_CHANGE_REASON);
        }
        return null;
    }

    private String buildStructuredCharacterPromptText(RightHandRolePropScene asset, String changeReason) {
        String assetName = Objects.nonNull(asset) ? StrUtil.blankToDefault(asset.getName(), "") : "";
        String descriptions =
                Objects.nonNull(asset) ? StrUtil.blankToDefault(asset.getIntroduction(), assetName) : assetName;
        try {
            com.fasterxml.jackson.databind.node.ObjectNode root = OBJECT_MAPPER.createObjectNode();
            root.put("assetType", ASSET_TYPE_CHARACTER);
            root.put("promptVersion", "v2");
            root.put("name", assetName);
            root.put("appearanceId", 0);
            root.put("changeReason", StrUtil.blankToDefault(changeReason, ""));
            root.put("descriptions", descriptions);
            return OBJECT_MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            log.warn(
                    "创建初始角色 form promptText 失败，降级为纯文本: assetId={}, err={}",
                    Objects.nonNull(asset) ? asset.getId() : null,
                    e.getMessage());
            return descriptions;
        }
    }

    private String buildStructuredScenePromptText(RightHandRolePropScene asset, String changeReason) {
        String assetName = Objects.nonNull(asset) ? StrUtil.blankToDefault(asset.getName(), "") : "";
        try {
            com.fasterxml.jackson.databind.node.ObjectNode root = OBJECT_MAPPER.createObjectNode();
            root.put("assetType", ASSET_TYPE_SCENE);
            root.put("promptVersion", "v2");
            root.put("name", assetName);
            root.put("changeReason", StrUtil.blankToDefault(changeReason, ""));
            root.put("title", assetName);
            root.put("sceneId", assetName);
            root.put("promptType", "right_hand_scene_four_view");
            root.put("aspectRatio", "");
            root.put("prompt", "");
            root.putNull("viewpoints");
            root.put("imageUsage", "");
            root.putNull("reference");
            return OBJECT_MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            log.warn(
                    "创建初始场景 form promptText 失败，降级为空: assetId={}, err={}",
                    Objects.nonNull(asset) ? asset.getId() : null,
                    e.getMessage());
            return "";
        }
    }

    private String buildSceneContextFromProfile(RightHandRolePropScene asset) {
        if (Objects.isNull(asset) || StrUtil.isBlank(asset.getProfileData())) {
            return "";
        }
        try {
            com.fasterxml.jackson.databind.JsonNode root = OBJECT_MAPPER.readTree(asset.getProfileData());
            if (Objects.isNull(root) || !root.isObject()) {
                return "";
            }
            String[] keys =
                    new String[] {"era_coordinate", "time_of_day", "date_coordinate", "weather", "environment_type"};
            java.util.List<String> parts = new java.util.ArrayList<>(keys.length);
            for (String key : keys) {
                com.fasterxml.jackson.databind.JsonNode node = root.get(key);
                if (Objects.nonNull(node) && node.isTextual()) {
                    String val = node.asText("").trim();
                    if (StrUtil.isNotBlank(val)) {
                        parts.add(val);
                    }
                }
            }
            return parts.isEmpty() ? "" : String.join(",", parts);
        } catch (Exception e) {
            log.warn(
                    "拼装 scene_context 失败,降级为空串: assetId={}, err={}",
                    Objects.nonNull(asset) ? asset.getId() : null,
                    e.getMessage());
            return "";
        }
    }

    private String buildStructuredPropPromptText(RightHandRolePropScene asset, String changeReason) {
        String assetName = Objects.nonNull(asset) ? StrUtil.blankToDefault(asset.getName(), "") : "";
        try {
            com.fasterxml.jackson.databind.node.ObjectNode root = OBJECT_MAPPER.createObjectNode();
            root.put("assetType", ASSET_TYPE_PROP);
            root.put("promptVersion", "v2");
            root.put("name", assetName);
            root.put("changeReason", StrUtil.blankToDefault(changeReason, ""));
            root.put("title", assetName);
            root.put("promptType", "text_to_image");
            root.put("prompt", "");
            return OBJECT_MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            log.warn(
                    "创建初始道具 form promptText 失败，降级为空: assetId={}, err={}",
                    Objects.nonNull(asset) ? asset.getId() : null,
                    e.getMessage());
            return "";
        }
    }

    private com.fasterxml.jackson.databind.node.ArrayNode parseAvailableSlotsToArrayNode(String availableSlotsJson) {
        if (StrUtil.isBlank(availableSlotsJson)) {
            return OBJECT_MAPPER.createArrayNode();
        }
        try {
            JsonNode arr = OBJECT_MAPPER.readTree(availableSlotsJson);
            if (Objects.nonNull(arr) && arr.isArray()) {
                return (com.fasterxml.jackson.databind.node.ArrayNode) arr;
            }
        } catch (Exception e) {
            log.warn("解析初始 form available_slots 失败，降级为空数组: err={}", e.getMessage());
        }
        return OBJECT_MAPPER.createArrayNode();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RpsAssetVO createForm(RpsFormCreateRequest request, Long userId) {
        String sourceType = request.getSourceType();
        if (StrUtil.isNotBlank(sourceType) && !UPLOAD_OFFICIAL_TYPES.contains(sourceType)) {
            log.info("从表创建失败，来源类型错误: sourceType={}", sourceType);
            throw new RuntimeException("来源类型错误");
        }
        RightHandRolePropScene mainAsset = getMainAssetOrThrow(request.getAssetId(), userId);

        Long effectiveProjectId = mainAsset.getProjectId();

        RightHandComicProject project = projectService.selectRightHandComicProjectById(effectiveProjectId);
        if (Objects.isNull(project)) {
            log.info("从表创建失败，项目不存在: projectId={}", effectiveProjectId);
            throw new RuntimeException("项目不存在");
        }

        String formName;
        if (StrUtil.isNotBlank(request.getName())) {
            formName = request.getName();
        } else if (StrUtil.isNotBlank(request.getChangeReason())) {
            formName = request.getChangeReason();
        } else {
            formName = "未命名形态";
        }

        RightHandRolePropSceneForm form = new RightHandRolePropSceneForm();
        form.setAssetId(request.getAssetId());
        form.setProjectId(effectiveProjectId);
        form.setUserId(userId);
        form.setName(formName);
        if (StrUtil.isNotBlank(request.getChangeReason())) {
            form.setChangeReason(request.getChangeReason());
        }
        form.setCreateSource(CREATE_SOURCE_MANUAL);
        form.setVisualDescStatus(VISUAL_DESC_STATUS_PENDING);
        form.setDelFlag(DEL_FLAG_NORMAL);
        form.setCreateTime(DateUtils.getNowDate());
        form.setCreateBy(String.valueOf(userId));

        if (Objects.equals(PROJECT_TYPE_MOVIE, project.getProjectType())) {
            form.setEpisodeId(0L);
        } else if (Objects.equals(PROJECT_TYPE_SERIES, project.getProjectType())) {
            Long effectiveEpisodeId = mainAsset.getEpisodeId();
            if (Objects.isNull(effectiveEpisodeId)) {
                log.info("从表创建失败，主资产无有效 episodeId: projectId={}, assetId={}", effectiveProjectId, request.getAssetId());
                throw new RuntimeException("主资产剧集信息异常");
            }
            if (effectiveEpisodeId > 0L
                    && Objects.nonNull(request.getEpisodeId())
                    && !Objects.equals(request.getEpisodeId(), effectiveEpisodeId)) {
                log.info(
                        "从表创建拒绝，episodeId 与主资产不一致: request={}, mainAsset={}",
                        request.getEpisodeId(),
                        effectiveEpisodeId);
                throw new RuntimeException("剧集与主资产不匹配");
            }
            form.setEpisodeId(effectiveEpisodeId);
        } else {
            log.info("从表创建失败，未知项目类型: projectType={}", project.getProjectType());
            throw new RuntimeException("项目类型异常");
        }

        rpsFormService.save(form);

        return buildAssetVO(mainAsset);
    }

    @Override
    public RpsAssetVO createAiForm(RpsFormCreateRequest request, Long userId) {
        log.info("AI生成从表形态接口待实现, userId={}, assetId={}", userId, request.getAssetId());
        throw new RuntimeException("功能开发中");
    }

    @Override
    public List<RpsAssetVO> queryAssetList(RpsQueryRequest request, Long userId) {
        LambdaQueryWrapper<RightHandRolePropScene> wrapper = Wrappers.lambdaQuery();
        if (Objects.nonNull(request.getProjectId())) {
            wrapper.eq(RightHandRolePropScene::getProjectId, request.getProjectId());
        }
        if (Objects.nonNull(request.getEpisodeId()) && request.getEpisodeId() > 0L) {
            wrapper.in(RightHandRolePropScene::getEpisodeId, 0L, request.getEpisodeId());
        } else if (Objects.nonNull(request.getEpisodeId())) {
            wrapper.eq(RightHandRolePropScene::getEpisodeId, request.getEpisodeId());
        }
        wrapper.eq(RightHandRolePropScene::getUserId, userId);
        wrapper.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        if (StrUtil.isNotBlank(request.getAssetType())) {
            wrapper.eq(RightHandRolePropScene::getAssetType, request.getAssetType());
        }
        wrapper.orderByDesc(RightHandRolePropScene::getCreateTime);
        List<RightHandRolePropScene> mainList = rpsService.list(wrapper);

        if (CollectionUtil.isEmpty(mainList)) {
            return new ArrayList<>();
        }

        List<Long> mainIds =
                mainList.stream().map(RightHandRolePropScene::getId).collect(Collectors.toList());

        Integer isUseFilter = request.getIsUse();
        java.util.Set<Long> inUseFormIds = null;
        if (Objects.nonNull(isUseFilter)) {
            LambdaQueryWrapper<RightHandRolePropSceneFormImage> imgWrapper = Wrappers.lambdaQuery();
            imgWrapper.select(RightHandRolePropSceneFormImage::getFormId);
            imgWrapper.in(RightHandRolePropSceneFormImage::getAssetId, mainIds);
            imgWrapper.eq(RightHandRolePropSceneFormImage::getIsUse, 1);
            imgWrapper.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
            List<RightHandRolePropSceneFormImage> inUseImgs = rpsFormImageService.list(imgWrapper);
            inUseFormIds = inUseImgs.stream()
                    .map(RightHandRolePropSceneFormImage::getFormId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            if (Objects.equals(isUseFilter, 1) && CollectionUtil.isEmpty(inUseFormIds)) {
                return new ArrayList<>();
            }
        }

        LambdaQueryWrapper<RightHandRolePropSceneForm> formWrapper = Wrappers.lambdaQuery();
        formWrapper.in(RightHandRolePropSceneForm::getAssetId, mainIds);
        formWrapper.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        if (Objects.nonNull(isUseFilter)) {
            if (Objects.equals(isUseFilter, 1)) {
                formWrapper.in(RightHandRolePropSceneForm::getId, inUseFormIds);
            } else {
                if (CollectionUtil.isNotEmpty(inUseFormIds)) {
                    formWrapper.notIn(RightHandRolePropSceneForm::getId, inUseFormIds);
                }
            }
        }
        formWrapper.orderByAsc(RightHandRolePropSceneForm::getCreateTime);
        List<RightHandRolePropSceneForm> allForms = rpsFormService.list(formWrapper);

        java.util.Map<Long, List<RightHandRolePropSceneForm>> formMap =
                allForms.stream().collect(Collectors.groupingBy(RightHandRolePropSceneForm::getAssetId));

        java.util.Map<Long, List<RightHandRolePropSceneFormImage>> imgMap = new java.util.HashMap<>();
        if (CollectionUtil.isNotEmpty(allForms)) {
            java.util.List<Long> allFormIds =
                    allForms.stream().map(RightHandRolePropSceneForm::getId).collect(Collectors.toList());
            LambdaQueryWrapper<RightHandRolePropSceneFormImage> imgListQuery = Wrappers.lambdaQuery();
            imgListQuery.in(RightHandRolePropSceneFormImage::getFormId, allFormIds);
            imgListQuery.eq(RightHandRolePropSceneFormImage::getIsUse, 1);
            imgListQuery.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
            imgListQuery.orderByAsc(RightHandRolePropSceneFormImage::getSortOrder);
            imgListQuery.orderByAsc(RightHandRolePropSceneFormImage::getCreateTime);
            imgMap = rpsFormImageService.list(imgListQuery).stream()
                    .collect(Collectors.groupingBy(RightHandRolePropSceneFormImage::getFormId));
        }
        final java.util.Map<Long, List<RightHandRolePropSceneFormImage>> finalImgMap = imgMap;

        java.util.Set<Long> characterAssetIds = mainList.stream()
                .filter(m -> Objects.equals(ASSET_TYPE_CHARACTER, m.getAssetType()))
                .map(RightHandRolePropScene::getId)
                .collect(Collectors.toSet());
        final java.util.Map<Long, cn.tolim.righthand.application.core.rps.voice.vo.RoleVoiceBindingVO> voiceBindingMap =
                CollectionUtil.isNotEmpty(characterAssetIds)
                        ? roleVoiceBindingBusinessService.queryByAssetIds(characterAssetIds, userId)
                        : java.util.Collections.emptyMap();

        return mainList.stream()
                .filter(main -> Objects.isNull(isUseFilter) || formMap.containsKey(main.getId()))
                .map(main -> {
                    List<RightHandRolePropSceneForm> forms = formMap.getOrDefault(main.getId(), new ArrayList<>());
                    String mainAssetType = main.getAssetType();
                    List<RpsFormVO> formVOs = forms.stream()
                            .map(f -> convertToFormVO(
                                    f, finalImgMap.getOrDefault(f.getId(), new ArrayList<>()), mainAssetType))
                            .collect(Collectors.toList());
                    RpsAssetVO vo = convertToAssetVO(main, formVOs);
                    if (Objects.equals(ASSET_TYPE_CHARACTER, main.getAssetType())) {
                        vo.setVoiceBinding(voiceBindingMap.get(main.getId()));
                    }
                    return vo;
                })
                .collect(Collectors.toList());
    }

    @Override
    public List<RpsFormVO> queryFormList(RpsFormListRequest request, Long userId) {
        if (Objects.isNull(request)) {
            log.info("形态列表查询失败，参数为空: userId={}", userId);
            throw new RuntimeException("参数缺失");
        }
        Long projectId = request.getProjectId();
        Long episodeId = request.getEpisodeId();
        Long assetId = request.getAssetId();
        String assetType = request.getAssetType();

        java.util.Set<Long> scopedAssetIds = null;
        if (StrUtil.isNotBlank(assetType)
                || Objects.nonNull(projectId)
                || Objects.nonNull(episodeId)
                || Objects.nonNull(assetId)) {
            LambdaQueryWrapper<RightHandRolePropScene> assetQ = Wrappers.lambdaQuery();
            assetQ.select(RightHandRolePropScene::getId, RightHandRolePropScene::getAssetType);
            assetQ.eq(RightHandRolePropScene::getUserId, userId);
            assetQ.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
            if (Objects.nonNull(assetId)) {
                assetQ.eq(RightHandRolePropScene::getId, assetId);
            }
            if (Objects.nonNull(projectId)) {
                assetQ.eq(RightHandRolePropScene::getProjectId, projectId);
            }
            if (Objects.nonNull(episodeId) && episodeId > 0L) {
                assetQ.in(RightHandRolePropScene::getEpisodeId, 0L, episodeId);
            } else if (Objects.nonNull(episodeId)) {
                assetQ.eq(RightHandRolePropScene::getEpisodeId, episodeId);
            }
            if (StrUtil.isNotBlank(assetType)) {
                assetQ.eq(RightHandRolePropScene::getAssetType, assetType);
            }
            List<RightHandRolePropScene> scopedAssets = rpsService.list(assetQ);
            scopedAssetIds =
                    scopedAssets.stream().map(RightHandRolePropScene::getId).collect(Collectors.toSet());
            if (CollectionUtil.isEmpty(scopedAssetIds)) {
                return new ArrayList<>();
            }
        }

        LambdaQueryWrapper<RightHandRolePropSceneForm> formQuery = Wrappers.lambdaQuery();
        formQuery.eq(RightHandRolePropSceneForm::getUserId, userId);
        formQuery.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        if (CollectionUtil.isNotEmpty(scopedAssetIds)) {
            formQuery.in(RightHandRolePropSceneForm::getAssetId, scopedAssetIds);
        }
        formQuery.orderByAsc(RightHandRolePropSceneForm::getAssetId);
        formQuery.orderByAsc(RightHandRolePropSceneForm::getCreateTime);
        List<RightHandRolePropSceneForm> forms = rpsFormService.list(formQuery);
        if (CollectionUtil.isEmpty(forms)) {
            return new ArrayList<>();
        }

        java.util.List<Long> formIdList =
                forms.stream().map(RightHandRolePropSceneForm::getId).collect(Collectors.toList());
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> imgQuery = Wrappers.lambdaQuery();
        imgQuery.in(RightHandRolePropSceneFormImage::getFormId, formIdList);
        imgQuery.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        imgQuery.orderByAsc(RightHandRolePropSceneFormImage::getSortOrder);
        imgQuery.orderByAsc(RightHandRolePropSceneFormImage::getCreateTime);
        java.util.Map<Long, List<RightHandRolePropSceneFormImage>> imgGrouped =
                rpsFormImageService.list(imgQuery).stream()
                        .collect(Collectors.groupingBy(RightHandRolePropSceneFormImage::getFormId));

        java.util.Set<Long> allAssetIds =
                forms.stream().map(RightHandRolePropSceneForm::getAssetId).collect(Collectors.toSet());
        LambdaQueryWrapper<RightHandRolePropScene> typeQ = Wrappers.lambdaQuery();
        typeQ.select(RightHandRolePropScene::getId, RightHandRolePropScene::getAssetType);
        typeQ.in(RightHandRolePropScene::getId, allAssetIds);
        java.util.Map<Long, String> assetTypeMap = rpsService.list(typeQ).stream()
                .collect(Collectors.toMap(
                        RightHandRolePropScene::getId, RightHandRolePropScene::getAssetType, (a, b) -> a));

        return forms.stream()
                .map(f -> convertToFormVO(
                        f,
                        imgGrouped.getOrDefault(f.getId(), new ArrayList<>()),
                        assetTypeMap.getOrDefault(f.getAssetId(), "")))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RpsAssetVO updateMainAsset(RpsUpdateMainRequest request, Long userId) {
        RightHandRolePropScene asset = getMainAssetForUpdateOrThrow(request.getId(), userId);
        String assetType = asset.getAssetType();

        if (Objects.equals(CREATE_SOURCE_MANUAL, asset.getCreateSource())) {
            if (Objects.nonNull(request.getName()) && StrUtil.isBlank(request.getName())) {
                log.info("手动更新主资产失败：name为空, assetId={}", request.getId());
                throw new RuntimeException("名称不能为空");
            }
            LambdaUpdateWrapper<RightHandRolePropScene> manualWrapper = Wrappers.lambdaUpdate();
            manualWrapper.eq(RightHandRolePropScene::getId, request.getId());
            manualWrapper.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
            if (StrUtil.isNotBlank(request.getName())) {
                rpsService.validateActiveNameAvailable(
                        asset.getProjectId(), userId, assetType, request.getName(), asset.getId());
                manualWrapper.set(RightHandRolePropScene::getName, request.getName());
                manualWrapper.set(
                        RightHandRolePropScene::getNameNormalized, rpsService.normalizeAssetName(request.getName()));
            }
            if (Objects.nonNull(request.getAliasesName())) {
                manualWrapper.set(RightHandRolePropScene::getAliasesName, request.getAliasesName());
            }
            manualWrapper.set(RightHandRolePropScene::getUpdateTime, DateUtils.getNowDate());
            manualWrapper.set(RightHandRolePropScene::getUpdateBy, String.valueOf(userId));
            try {
                if (!rpsService.update(manualWrapper)) {
                    log.error("手动更新主资产失败: assetId={}, userId={}", request.getId(), userId);
                    throw new RuntimeException("更新失败");
                }
            } catch (DuplicateKeyException e) {
                log.info("手动更新主资产名称冲突: assetId={}, userId={}", request.getId(), userId);
                throw new RuntimeException("名称已存在");
            }
            synchronizeSceneNameIfChanged(asset, request.getName(), userId);
            return buildAssetVO(rpsService.getById(request.getId()));
        }

        com.fasterxml.jackson.databind.node.ObjectNode profileNode =
                parseStoredProfileDataLenient(assetType, asset.getId(), asset.getProfileData());
        if (StrUtil.isNotBlank(request.getProfileData())) {
            com.fasterxml.jackson.databind.node.ObjectNode incoming =
                    parseProfileDataStrict(assetType, request.getProfileData());
            mergeProfileData(profileNode, incoming);
        }
        applyUpdateRequestFieldsToProfileData(assetType, request, profileNode);
        validateAvailableSlotsJson(extractAvailableSlotsString(profileNode));

        validateUpdateMergedProfileData(assetType, profileNode, request.getId());

        RightHandRolePropScene synced = new RightHandRolePropScene();
        syncMainColumnsFromProfileData(assetType, profileNode, synced);

        if (StrUtil.isNotBlank(synced.getName())) {
            rpsService.validateActiveNameAvailable(
                    asset.getProjectId(), userId, assetType, synced.getName(), asset.getId());
        }

        LambdaUpdateWrapper<RightHandRolePropScene> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandRolePropScene::getId, request.getId());
        updateWrapper.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        updateWrapper.set(RightHandRolePropScene::getProfileData, profileNode.toString());
        if (StrUtil.isNotBlank(synced.getName())) {
            updateWrapper.set(RightHandRolePropScene::getName, synced.getName());
            updateWrapper.set(
                    RightHandRolePropScene::getNameNormalized, rpsService.normalizeAssetName(synced.getName()));
        }
        if (StrUtil.isNotBlank(synced.getAliasesName()))
            updateWrapper.set(RightHandRolePropScene::getAliasesName, synced.getAliasesName());
        if (StrUtil.isNotBlank(synced.getIntroduction()))
            updateWrapper.set(RightHandRolePropScene::getIntroduction, synced.getIntroduction());
        if (StrUtil.isNotBlank(synced.getGender()))
            updateWrapper.set(RightHandRolePropScene::getGender, synced.getGender());
        if (StrUtil.isNotBlank(synced.getAgeRange()))
            updateWrapper.set(RightHandRolePropScene::getAgeRange, synced.getAgeRange());
        if (StrUtil.isNotBlank(synced.getRoleLevel()))
            updateWrapper.set(RightHandRolePropScene::getRoleLevel, synced.getRoleLevel());
        if (StrUtil.isNotBlank(synced.getSummary()))
            updateWrapper.set(RightHandRolePropScene::getSummary, synced.getSummary());
        if (StrUtil.isNotBlank(synced.getAvailableSlots()))
            updateWrapper.set(RightHandRolePropScene::getAvailableSlots, synced.getAvailableSlots());
        if (Objects.nonNull(synced.getHasCrowd()))
            updateWrapper.set(RightHandRolePropScene::getHasCrowd, synced.getHasCrowd());
        if (Objects.nonNull(synced.getCrowdDescription()))
            updateWrapper.set(RightHandRolePropScene::getCrowdDescription, synced.getCrowdDescription());
        if (Objects.nonNull(request.getExpectedAppearances())) {
            validateExpectedAppearances(request.getExpectedAppearances(), request.getId());
            updateWrapper.set(
                    RightHandRolePropScene::getExpectedAppearances,
                    serializeExpectedAppearances(request.getExpectedAppearances()));
        }
        updateWrapper.set(RightHandRolePropScene::getUpdateTime, DateUtils.getNowDate());
        updateWrapper.set(RightHandRolePropScene::getUpdateBy, String.valueOf(userId));
        try {
            if (!rpsService.update(updateWrapper)) {
                log.error("更新主资产失败: assetId={}, userId={}", request.getId(), userId);
                throw new RuntimeException("更新失败");
            }
        } catch (DuplicateKeyException e) {
            log.info("更新主资产名称冲突: assetId={}, userId={}", request.getId(), userId);
            throw new RuntimeException("名称已存在");
        }
        synchronizeSceneNameIfChanged(asset, synced.getName(), userId);

        RpsAssetVO vo = buildAssetVO(rpsService.getById(request.getId()));
        applyVoiceRematchIfNeeded(asset, synced, userId, vo);
        return vo;
    }

    private void synchronizeSceneNameIfChanged(RightHandRolePropScene asset, String newName, Long userId) {
        if (!ASSET_TYPE_SCENE.equals(asset.getAssetType())
                || StrUtil.isBlank(newName)
                || Objects.equals(asset.getName(), newName)) {
            return;
        }
        int count = storyboardSceneSnapshotService.synchronizeSceneName(
                asset.getProjectId(), userId, asset.getName(), newName);
        log.info("场景改名已同步分镜快照: assetId={}, projectId={}, count={}", asset.getId(), asset.getProjectId(), count);
    }

    private void applyVoiceRematchIfNeeded(
            RightHandRolePropScene oldAsset, RightHandRolePropScene synced, Long userId, RpsAssetVO vo) {
        if (Objects.isNull(vo) || Objects.isNull(oldAsset) || !ASSET_TYPE_CHARACTER.equals(oldAsset.getAssetType())) {
            return;
        }
        String newGender = StrUtil.isNotBlank(synced.getGender()) ? synced.getGender() : oldAsset.getGender();
        String newAge = StrUtil.isNotBlank(synced.getAgeRange()) ? synced.getAgeRange() : oldAsset.getAgeRange();
        boolean changed = !Objects.equals(StrUtil.trimToEmpty(oldAsset.getGender()), StrUtil.trimToEmpty(newGender))
                || !Objects.equals(StrUtil.trimToEmpty(oldAsset.getAgeRange()), StrUtil.trimToEmpty(newAge));
        if (!changed) {
            return;
        }
        try {
            boolean voiceChanged = roleVoiceAutoBindService.rematchForCharacter(oldAsset.getId(), userId);
            if (voiceChanged) {
                vo.setVoiceChanged(Boolean.TRUE);
                vo.setVoiceChangedTip("部分镜头音色已变，是否重配");
            }
        } catch (Exception e) {
            log.error("角色改性别/年龄后音色重绑失败（不影响编辑）: assetId={}, err={}", oldAsset.getId(), e.getMessage(), e);
        }
    }

    @Override
    public RpsFormVO updateFormAsset(RpsUpdateFormRequest request, Long userId) {
        LambdaQueryWrapper<RightHandRolePropSceneForm> queryWrapper = Wrappers.lambdaQuery();
        queryWrapper.eq(RightHandRolePropSceneForm::getId, request.getId());
        queryWrapper.eq(RightHandRolePropSceneForm::getUserId, userId);
        queryWrapper.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        queryWrapper.select(
                RightHandRolePropSceneForm::getId,
                RightHandRolePropSceneForm::getAssetId,
                RightHandRolePropSceneForm::getPromptText,
                RightHandRolePropSceneForm::getName,
                RightHandRolePropSceneForm::getChangeReason,
                RightHandRolePropSceneForm::getCreateSource);
        RightHandRolePropSceneForm form = rpsFormService.getOne(queryWrapper);
        if (Objects.isNull(form)) {
            log.info("更新从表失败，形态不存在: formId={}", request.getId());
            throw new RuntimeException("形态不存在");
        }

        RightHandRolePropScene mainAsset = getMainAssetOrThrow(form.getAssetId(), userId);
        String assetType = mainAsset.getAssetType();

        if (StrUtil.isBlank(request.getPromptText()) && hasStructuredFields(assetType, request)) {
            com.fasterxml.jackson.databind.node.ObjectNode baseNode =
                    parseStoredFormPromptTextLenient(assetType, request.getId(), form.getPromptText());
            mergeFormFlatFieldsIntoPromptText(assetType, request, baseNode);
            normalizeFormPromptText(assetType, baseNode);
            request.setPromptText(baseNode.toString());
        }

        if (Objects.equals(CREATE_SOURCE_MANUAL, form.getCreateSource())) {
            if (Objects.nonNull(request.getName()) && StrUtil.isBlank(request.getName())) {
                log.info("手动更新形态失败：name为空, formId={}", request.getId());
                throw new RuntimeException("名称不能为空");
            }
            LambdaUpdateWrapper<RightHandRolePropSceneForm> manualWrapper = Wrappers.lambdaUpdate();
            manualWrapper.eq(RightHandRolePropSceneForm::getId, request.getId());
            manualWrapper.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
            if (StrUtil.isNotBlank(request.getName())) {
                manualWrapper.set(RightHandRolePropSceneForm::getName, request.getName());
            }
            if (Objects.nonNull(request.getChangeReason())) {
                manualWrapper.set(RightHandRolePropSceneForm::getChangeReason, request.getChangeReason());
            }
            if (StrUtil.isNotBlank(request.getPromptText())) {
                manualWrapper.set(RightHandRolePropSceneForm::getPromptText, request.getPromptText());
            }
            manualWrapper.set(RightHandRolePropSceneForm::getUpdateTime, DateUtils.getNowDate());
            manualWrapper.set(RightHandRolePropSceneForm::getUpdateBy, String.valueOf(userId));
            rpsFormService.update(manualWrapper);
            syncMainAssetIntroductionFromPromptText(form.getAssetId(), request.getPromptText());
            RightHandRolePropSceneForm manualUpdated = rpsFormService.getById(request.getId());
            return convertToFormVO(manualUpdated, assetType);
        }

        if (StrUtil.isBlank(request.getName())
                && StrUtil.isBlank(request.getChangeReason())
                && StrUtil.isBlank(request.getPromptText())) {
            log.info("更新从表失败，名称/变更原因/提示词均为空: id={}", request.getId());
            throw new RuntimeException("更新内容不存在");
        }

        LambdaUpdateWrapper<RightHandRolePropSceneForm> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandRolePropSceneForm::getId, request.getId());
        updateWrapper.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        if (StrUtil.isNotBlank(request.getName())) {
            updateWrapper.set(RightHandRolePropSceneForm::getName, request.getName());
        }
        if (StrUtil.isNotBlank(request.getChangeReason())) {
            updateWrapper.set(RightHandRolePropSceneForm::getChangeReason, request.getChangeReason());
        }
        if (StrUtil.isNotBlank(request.getPromptText())) {
            updateWrapper.set(RightHandRolePropSceneForm::getPromptText, request.getPromptText());
            syncFormColumnsFromPromptText(request, updateWrapper);
        }
        updateWrapper.set(RightHandRolePropSceneForm::getUpdateTime, DateUtils.getNowDate());
        updateWrapper.set(RightHandRolePropSceneForm::getUpdateBy, String.valueOf(userId));
        rpsFormService.update(updateWrapper);

        syncMainAssetIntroductionFromPromptText(form.getAssetId(), request.getPromptText());

        RightHandRolePropSceneForm updatedForm = rpsFormService.getById(request.getId());
        return convertToFormVO(updatedForm, assetType);
    }

    private void syncMainAssetIntroductionFromPromptText(Long assetId, String promptText) {
        if (Objects.isNull(assetId) || StrUtil.isBlank(promptText)) {
            return;
        }
        try {
            JsonNode tree = OBJECT_MAPPER.readTree(promptText);
            if (Objects.isNull(tree)) {
                return;
            }
            JsonNode target = tree.isArray() && !tree.isEmpty() ? tree.get(0) : tree;
            if (Objects.isNull(target) || !target.isObject()) {
                return;
            }
            JsonNode promptNode = target.get("prompt");
            if (Objects.isNull(promptNode) || !promptNode.isTextual()) {
                return;
            }
            String promptStr = promptNode.asText("");
            if (StrUtil.isBlank(promptStr)) {
                return;
            }
            LambdaUpdateWrapper<RightHandRolePropScene> assetWrapper = Wrappers.lambdaUpdate();
            assetWrapper.eq(RightHandRolePropScene::getId, assetId);
            assetWrapper.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
            assetWrapper.set(RightHandRolePropScene::getIntroduction, promptStr);
            assetWrapper.set(RightHandRolePropScene::getUpdateTime, DateUtils.getNowDate());
            rpsService.update(assetWrapper);
        } catch (Exception e) {
            log.info("同步 prompt 到主资产 introduction 失败: assetId={}, err={}", assetId, e.getMessage());
        }
    }

    @Override
    @Transactional
    public void deleteAsset(RpsDeleteRequest request, Long userId) {
        Long id = request.getId();
        Long formId = request.getFormId();
        RightHandRolePropScene asset = getMainAssetOrThrow(id, userId);

        if (Objects.nonNull(formId)) {
            LambdaQueryWrapper<RightHandRolePropSceneForm> formCheckWrapper = Wrappers.lambdaQuery();
            formCheckWrapper.select(RightHandRolePropSceneForm::getId);
            formCheckWrapper.eq(RightHandRolePropSceneForm::getId, formId);
            formCheckWrapper.eq(RightHandRolePropSceneForm::getAssetId, id);
            formCheckWrapper.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
            if (Objects.isNull(rpsFormService.getOne(formCheckWrapper))) {
                log.info("删除从表失败，形态不存在或不属于该资产: assetId={}, formId={}", id, formId);
                throw new RuntimeException("形态不存在");
            }
            LambdaQueryWrapper<RightHandRolePropSceneForm> aliveFormQuery = Wrappers.lambdaQuery();
            aliveFormQuery.select(RightHandRolePropSceneForm::getId);
            aliveFormQuery.eq(RightHandRolePropSceneForm::getAssetId, id);
            aliveFormQuery.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
            long aliveFormCount = rpsFormService.count(aliveFormQuery);
            if (aliveFormCount <= 1) {
                log.info("删除拦截，资产仅剩唯一形态: assetId={}, formId={}", id, formId);
                throw new RuntimeException("不能删全部");
            }

            cascadeDeleteFormImagesByForm(formId, userId);
            rpsFormService
                    .getBaseMapper()
                    .delete(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                            .eq(RightHandRolePropSceneForm::getId, formId));
        } else {
            cascadeDeleteFormImagesByAsset(id, userId);
            rpsFormService
                    .getBaseMapper()
                    .delete(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                            .eq(RightHandRolePropSceneForm::getAssetId, id));
            rpsService
                    .getBaseMapper()
                    .delete(Wrappers.<RightHandRolePropScene>lambdaQuery().eq(RightHandRolePropScene::getId, id));
            if (Objects.equals(ASSET_TYPE_SCENE, asset.getAssetType())) {
                cascadeDeleteScenePlotsByScene(id, userId);
            }
        }

        log.info("硬删除完成: id={}, formId={}", id, formId);
    }

    @Override
    public BatchOperationResultVO deleteAssetBatch(List<Long> ids, Long userId) {
        BatchOperationResultVO result = new BatchOperationResultVO();
        if (CollectionUtil.isEmpty(ids)) {
            log.info("批量删除资产：入参为空, userId={}", userId);
            return result.summarize();
        }
        for (Long assetId : ids) {
            try {
                RpsDeleteRequest single = new RpsDeleteRequest();
                single.setId(assetId);
                self.deleteAsset(single, userId);
                result.addSuccess(assetId);
            } catch (RuntimeException e) {
                log.error("批量删除资产-单条失败: assetId={}, userId={}, err={}", assetId, userId, e.getMessage(), e);
                result.addFailure(assetId, TaskErrorPresentation.toUserMessage(e.getMessage(), "操作失败"));
            }
        }
        log.info(
                "批量删除资产完成: userId={}, total={}, success={}, fail={}",
                userId,
                ids.size(),
                result.getSuccessIds().size(),
                result.getFailures().size());
        return result.summarize();
    }

    private void cascadeDeleteFormImagesByForm(Long formId, Long userId) {
        List<RightHandRolePropSceneFormImage> imgs =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(RightHandRolePropSceneFormImage::getImageUrl)
                        .eq(RightHandRolePropSceneFormImage::getFormId, formId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId));
        List<String> urls =
                imgs.stream().map(RightHandRolePropSceneFormImage::getImageUrl).collect(Collectors.toList());
        rpsFormImageService
                .getBaseMapper()
                .delete(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .eq(RightHandRolePropSceneFormImage::getFormId, formId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId));
        mediaOssCleanupService.cleanupFiles(urls);
    }

    private void cascadeDeleteFormImagesByAsset(Long assetId, Long userId) {
        List<RightHandRolePropSceneFormImage> imgs =
                rpsFormImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(RightHandRolePropSceneFormImage::getImageUrl)
                        .eq(RightHandRolePropSceneFormImage::getAssetId, assetId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId));
        List<String> urls =
                imgs.stream().map(RightHandRolePropSceneFormImage::getImageUrl).collect(Collectors.toList());
        rpsFormImageService
                .getBaseMapper()
                .delete(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .eq(RightHandRolePropSceneFormImage::getAssetId, assetId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId));
        mediaOssCleanupService.cleanupFiles(urls);
    }

    private void cascadeDeleteScenePlotsByScene(Long sceneId, Long userId) {
        scenePlotService
                .getBaseMapper()
                .delete(Wrappers.<RightHandScenePlot>lambdaQuery()
                        .eq(RightHandScenePlot::getSceneId, sceneId)
                        .eq(RightHandScenePlot::getUserId, userId));
    }

    @Override
    @Transactional
    public void useForm(Long imageId, Long userId) {
        formImageSelectionService.selectImage(imageId, userId);
    }

    @Override
    @Transactional
    public void unuseForm(Long imageId, Long userId) {
        formImageSelectionService.unselectImage(imageId, userId);
    }

    @Override
    public BatchOperationResultVO useFormBatch(Long projectId, List<Long> imageIds, Long userId) {
        BatchOperationResultVO result = new BatchOperationResultVO();
        if (CollectionUtil.isEmpty(imageIds)) {
            log.info("批量设置使用中：入参为空, userId={}", userId);
            return result.summarize();
        }
        validateProjectOwnership(projectId, userId);
        for (Long imageId : imageIds) {
            try {
                RightHandRolePropSceneFormImage probe = loadFormImageProjectProbe(imageId, userId);
                if (Objects.isNull(probe)) {
                    result.addFailure(imageId, "图片不存在");
                    continue;
                }
                if (!Objects.equals(probe.getProjectId(), projectId)) {
                    log.info(
                            "批量设置使用中-项目不匹配: imageId={}, imgProjectId={}, reqProjectId={}, userId={}",
                            imageId,
                            probe.getProjectId(),
                            projectId,
                            userId);
                    result.addFailure(imageId, "项目不匹配");
                    continue;
                }
                self.useForm(imageId, userId);
                result.addSuccess(imageId);
            } catch (ServiceException e) {
                log.info("批量设置使用中-业务校验失败: imageId={}, userId={}, err={}", imageId, userId, e.getMessage());
                result.addFailure(imageId, e.getMessage());
            } catch (RuntimeException e) {
                log.error("批量设置使用中-单条失败: imageId={}, userId={}, err={}", imageId, userId, e.getMessage(), e);
                result.addFailure(imageId, TaskErrorPresentation.toUserMessage(e.getMessage(), "操作失败"));
            }
        }
        log.info(
                "批量设置使用中完成: userId={}, projectId={}, total={}, success={}, fail={}",
                userId,
                projectId,
                imageIds.size(),
                result.getSuccessIds().size(),
                result.getFailures().size());
        return result.summarize();
    }

    @Override
    public BatchOperationResultVO unuseFormBatch(Long projectId, List<Long> imageIds, Long userId) {
        BatchOperationResultVO result = new BatchOperationResultVO();
        if (CollectionUtil.isEmpty(imageIds)) {
            log.info("批量取消使用中：入参为空, userId={}", userId);
            return result.summarize();
        }
        validateProjectOwnership(projectId, userId);
        for (Long imageId : imageIds) {
            try {
                RightHandRolePropSceneFormImage probe = loadFormImageProjectProbe(imageId, userId);
                if (Objects.isNull(probe)) {
                    result.addFailure(imageId, "图片不存在");
                    continue;
                }
                if (!Objects.equals(probe.getProjectId(), projectId)) {
                    log.info(
                            "批量取消使用中-项目不匹配: imageId={}, imgProjectId={}, reqProjectId={}, userId={}",
                            imageId,
                            probe.getProjectId(),
                            projectId,
                            userId);
                    result.addFailure(imageId, "项目不匹配");
                    continue;
                }
                self.unuseForm(imageId, userId);
                result.addSuccess(imageId);
            } catch (ServiceException e) {
                log.info("批量取消使用中-业务校验失败: imageId={}, userId={}, err={}", imageId, userId, e.getMessage());
                result.addFailure(imageId, e.getMessage());
            } catch (RuntimeException e) {
                log.error("批量取消使用中-单条失败: imageId={}, userId={}, err={}", imageId, userId, e.getMessage(), e);
                result.addFailure(imageId, TaskErrorPresentation.toUserMessage(e.getMessage(), "操作失败"));
            }
        }
        log.info(
                "批量取消使用中完成: userId={}, projectId={}, total={}, success={}, fail={}",
                userId,
                projectId,
                imageIds.size(),
                result.getSuccessIds().size(),
                result.getFailures().size());
        return result.summarize();
    }

    private void validateProjectOwnership(Long projectId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(userId)) {
            log.info("项目范围校验失败：参数缺失, projectId={}, userId={}", projectId, userId);
            throw new RuntimeException("参数缺失");
        }
        RightHandComicProject project = projectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                .select(RightHandComicProject::getId)
                .eq(RightHandComicProject::getId, projectId)
                .eq(RightHandComicProject::getUserId, userId)
                .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                .last("LIMIT 1"));
        if (Objects.isNull(project)) {
            log.info("项目范围校验失败：项目不存在或不属于当前用户, projectId={}, userId={}", projectId, userId);
            throw new RuntimeException("项目不存在或无权限操作");
        }
    }

    private RightHandRolePropSceneFormImage loadFormImageProjectProbe(Long imageId, Long userId) {
        if (Objects.isNull(imageId)) {
            return null;
        }
        return rpsFormImageService.getOne(
                Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(RightHandRolePropSceneFormImage::getId, RightHandRolePropSceneFormImage::getProjectId)
                        .eq(RightHandRolePropSceneFormImage::getId, imageId)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"),
                false);
    }

    private void validateMainAssetType(String assetType) {
        if (StrUtil.isBlank(assetType) || !MAIN_ASSET_TYPES.contains(assetType)) {
            log.info("资产类型校验失败: assetType={}", assetType);
            throw new RuntimeException("类型不在范围内");
        }
    }

    private void validateName(String name) {
        if (StrUtil.isBlank(name)) {
            log.info("名称校验失败：名称为空");
            throw new RuntimeException("名称不能为空");
        }
    }

    private void validateExpectedAppearances(
            java.util.List<cn.tolim.righthand.application.core.rps.dto.ExpectedAppearanceItem> items, Long assetId) {
        if (CollectionUtil.isEmpty(items)) {
            log.info("expected_appearances 校验失败：数组为空, assetId={}", assetId);
            throw new RuntimeException("请填写形态");
        }
        for (int i = 0; i < items.size(); i++) {
            cn.tolim.righthand.application.core.rps.dto.ExpectedAppearanceItem item = items.get(i);
            if (Objects.isNull(item)) {
                log.info("expected_appearances[{}] 为 null, assetId={}", i, assetId);
                throw new RuntimeException("形态数据异常");
            }
            if (Objects.isNull(item.getId())) {
                log.info("expected_appearances[{}].id 为空, assetId={}", i, assetId);
                throw new RuntimeException("请填写形态ID");
            }
            if (item.getId() < 0) {
                log.info("expected_appearances[{}].id 为负数: {}, assetId={}", i, item.getId(), assetId);
                throw new RuntimeException("形态ID无效");
            }
            if (StrUtil.isBlank(item.getName())) {
                log.info("expected_appearances[{}].name 为空, assetId={}", i, assetId);
                throw new RuntimeException("请填写形态名");
            }
            if (StrUtil.isBlank(item.getChangeReason())) {
                log.info("expected_appearances[{}].changeReason 为空, assetId={}", i, assetId);
                throw new RuntimeException("请填写变更原因");
            }
        }
    }

    private String serializeExpectedAppearances(
            java.util.List<cn.tolim.righthand.application.core.rps.dto.ExpectedAppearanceItem> items) {
        if (CollectionUtil.isEmpty(items)) {
            return "[]";
        }
        try {
            com.fasterxml.jackson.databind.node.ArrayNode arr = OBJECT_MAPPER.createArrayNode();
            for (cn.tolim.righthand.application.core.rps.dto.ExpectedAppearanceItem item : items) {
                com.fasterxml.jackson.databind.node.ObjectNode node = OBJECT_MAPPER.createObjectNode();
                node.put("id", item.getId());
                node.put("name", item.getName());
                node.put("change_reason", item.getChangeReason());
                arr.add(node);
            }
            return OBJECT_MAPPER.writeValueAsString(arr);
        } catch (Exception e) {
            log.error("expected_appearances 序列化失败: err={}", e.getMessage());
            throw new RuntimeException("形态数据异常");
        }
    }

    private void validateCreateRequiredFields(
            String assetType, com.fasterxml.jackson.databind.node.ObjectNode profileNode) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            requireProfileText(profileNode, "name", "请填写名称", null);
            requireProfileText(profileNode, "gender", "请填写性别", null);
            requireProfileText(profileNode, "age_range", "请填写年龄", null);
            requireProfileText(profileNode, "introduction", "请填写介绍", null);
            requireProfileText(profileNode, "archetype", "请填写原型", null);
            requireProfileText(profileNode, "era_period", "请填写时代", null);
            requireProfileText(profileNode, "occupation", "请填写职业", null);
            requireProfileText(profileNode, "role_level", "请填写层级", null);
            requireProfileNode(profileNode, "costume_tier", "请填写服装", null);
            requireProfileText(profileNode, "social_class", "请填写阶层", null);
            requireProfileArray(profileNode, "visual_keywords", "请填写关键词", null);
            requireProfileArray(profileNode, "personality_tags", "请填写性格", null);
            requireProfileArray(profileNode, "suggested_colors", "请填写配色", null);
            requireProfileText(profileNode, "primary_identifier", "请填写特征", null);
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            requireProfileText(profileNode, "name", "请填写名称", null);
            requireProfileText(profileNode, "summary", "请填写概要", null);
            requireProfileText(profileNode, "introduction", "请填写描述", null);
            requireProfileArray(profileNode, "available_slots", "请填写槽位", null);
            requireProfileNode(profileNode, "has_crowd", "请填写人群", null);
            if (!profileNode.has("crowd_description")
                    || profileNode.get("crowd_description").isNull()) {
                log.info("场景创建校验失败：人群描述缺失");
                throw new RuntimeException("请填写人群");
            }
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            requireProfileText(profileNode, "name", "请填写名称", null);
            requireProfileText(profileNode, "summary", "请填写概要", null);
            requireProfileText(profileNode, "introduction", "请填写描述", null);
        }
    }

    private void validateUpdateMergedProfileData(
            String assetType, com.fasterxml.jackson.databind.node.ObjectNode profileNode, Long assetId) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            requireProfileText(profileNode, "name", "请填写名称", assetId);
            requireProfileText(profileNode, "gender", "请填写性别", assetId);
            requireProfileText(profileNode, "age_range", "请填写年龄", assetId);
            requireProfileText(profileNode, "introduction", "请填写介绍", assetId);
            requireProfileText(profileNode, "archetype", "请填写原型", assetId);
            requireProfileText(profileNode, "era_period", "请填写时代", assetId);
            requireProfileText(profileNode, "occupation", "请填写职业", assetId);
            requireProfileText(profileNode, "role_level", "请填写层级", assetId);
            requireProfileNode(profileNode, "costume_tier", "请填写服装", assetId);
            requireProfileText(profileNode, "social_class", "请填写阶层", assetId);
            requireProfileArray(profileNode, "visual_keywords", "请填写关键词", assetId);
            requireProfileArray(profileNode, "personality_tags", "请填写性格", assetId);
            requireProfileArray(profileNode, "suggested_colors", "请填写配色", assetId);
            requireProfileText(profileNode, "primary_identifier", "请填写特征", assetId);
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            requireProfileText(profileNode, "name", "请填写名称", assetId);
            requireProfileText(profileNode, "summary", "请填写概要", assetId);
            requireProfileText(profileNode, "introduction", "请填写描述", assetId);
            requireProfileArray(profileNode, "available_slots", "请填写槽位", assetId);
            requireProfileNode(profileNode, "has_crowd", "请填写人群", assetId);
            if (!profileNode.has("crowd_description")
                    || profileNode.get("crowd_description").isNull()) {
                log.info("场景更新校验失败：人群描述缺失, assetId={}", assetId);
                throw new RuntimeException("请填写人群");
            }
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            requireProfileText(profileNode, "name", "请填写名称", assetId);
            requireProfileText(profileNode, "summary", "请填写概要", assetId);
            requireProfileText(profileNode, "introduction", "请填写描述", assetId);
        }
    }

    private void requireProfileText(
            com.fasterxml.jackson.databind.node.ObjectNode node, String key, String errorMsg, Long assetId) {
        String val = readJsonText(node, key);
        if (StrUtil.isBlank(val)) {
            log.info("更新校验失败：{}为空, assetId={}", key, assetId);
            throw new RuntimeException(errorMsg);
        }
    }

    private void requireProfileNode(
            com.fasterxml.jackson.databind.node.ObjectNode node, String key, String errorMsg, Long assetId) {
        JsonNode v = node.get(key);
        if (Objects.isNull(v) || v.isNull()) {
            log.info("更新校验失败：{}缺失, assetId={}", key, assetId);
            throw new RuntimeException(errorMsg);
        }
    }

    private void requireProfileArray(
            com.fasterxml.jackson.databind.node.ObjectNode node, String key, String errorMsg, Long assetId) {
        JsonNode v = node.get(key);
        if (Objects.isNull(v) || v.isNull() || !v.isArray() || v.isEmpty()) {
            log.info("更新校验失败：{}为空或非数组, assetId={}", key, assetId);
            throw new RuntimeException(errorMsg);
        }
    }

    private RightHandRolePropScene getMainAssetOrThrow(Long assetId, Long userId) {
        return getMainAssetOrThrow(assetId, userId, false);
    }

    private RightHandRolePropScene getMainAssetForUpdateOrThrow(Long assetId, Long userId) {
        return getMainAssetOrThrow(assetId, userId, true);
    }

    private RightHandRolePropScene getMainAssetOrThrow(Long assetId, Long userId, boolean forUpdate) {
        LambdaQueryWrapper<RightHandRolePropScene> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandRolePropScene::getId, assetId);
        wrapper.eq(RightHandRolePropScene::getUserId, userId);
        wrapper.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        if (forUpdate) {
            wrapper.last("FOR UPDATE");
        }
        RightHandRolePropScene asset = rpsService.getOne(wrapper);
        if (Objects.isNull(asset)) {
            log.info("主表资产不存在: assetId={}", assetId);
            throw new RuntimeException("资产不存在");
        }
        return asset;
    }

    private RpsAssetVO buildAssetVO(RightHandRolePropScene mainAsset) {
        LambdaQueryWrapper<RightHandRolePropSceneForm> formWrapper = Wrappers.lambdaQuery();
        formWrapper.eq(RightHandRolePropSceneForm::getAssetId, mainAsset.getId());
        formWrapper.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        formWrapper.orderByAsc(RightHandRolePropSceneForm::getCreateTime);
        List<RightHandRolePropSceneForm> forms = rpsFormService.list(formWrapper);

        String assetType = mainAsset.getAssetType();
        return convertToAssetVO(
                mainAsset,
                forms.stream().map(f -> convertToFormVO(f, assetType)).collect(Collectors.toList()));
    }

    private String extractImageName(String imageUrl) {
        if (StrUtil.isBlank(imageUrl)) {
            return "未命名";
        }
        int lastSlash = imageUrl.lastIndexOf('/');
        if (lastSlash >= 0 && lastSlash < imageUrl.length() - 1) {
            String fileName = imageUrl.substring(lastSlash + 1);
            int dotIndex = fileName.lastIndexOf('.');
            return dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
        }
        return "未命名";
    }

    private com.fasterxml.jackson.databind.node.ObjectNode parseProfileDataStrict(
            String assetType, String rawProfileData) {
        if (StrUtil.isBlank(rawProfileData)) {
            return OBJECT_MAPPER.createObjectNode();
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(rawProfileData);
            if (Objects.isNull(parsed) || !parsed.isObject()) {
                log.info("profileData 非 JSON 对象: assetType={}", assetType);
                throw new RuntimeException("档案格式错");
            }
            return (com.fasterxml.jackson.databind.node.ObjectNode) parsed;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.info("profileData 解析失败: assetType={}, err={}", assetType, e.getMessage());
            throw new RuntimeException("档案格式错");
        }
    }

    private com.fasterxml.jackson.databind.node.ObjectNode parseStoredProfileDataLenient(
            String assetType, Long assetId, String storedProfileData) {
        if (StrUtil.isBlank(storedProfileData)) {
            return OBJECT_MAPPER.createObjectNode();
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(storedProfileData);
            if (Objects.isNull(parsed) || !parsed.isObject()) {
                log.warn(
                        "库存 profileData 非 JSON 对象，降级为空对象继续编辑: assetId={}, assetType={}, contentLen={}",
                        assetId,
                        assetType,
                        StrUtil.length(storedProfileData));
                return OBJECT_MAPPER.createObjectNode();
            }
            return (com.fasterxml.jackson.databind.node.ObjectNode) parsed;
        } catch (Exception e) {
            log.warn(
                    "库存 profileData 解析失败，降级为空对象继续编辑: assetId={}, assetType={}, err={}",
                    assetId,
                    assetType,
                    e.getMessage());
            return OBJECT_MAPPER.createObjectNode();
        }
    }

    private void mergeProfileData(
            com.fasterxml.jackson.databind.node.ObjectNode base,
            com.fasterxml.jackson.databind.node.ObjectNode overlay) {
        if (Objects.isNull(overlay) || overlay.isEmpty()) {
            return;
        }
        java.util.Iterator<java.util.Map.Entry<String, JsonNode>> it = overlay.fields();
        while (it.hasNext()) {
            java.util.Map.Entry<String, JsonNode> entry = it.next();
            base.set(entry.getKey(), entry.getValue());
        }
    }

    private void applyCreateRequestFieldsToProfileData(
            String assetType, RpsCreateRequest req, com.fasterxml.jackson.databind.node.ObjectNode node) {
        if (StrUtil.isNotBlank(req.getName())) node.put("name", req.getName());
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            if (StrUtil.isNotBlank(req.getAliasesName())) node.put("aliases", req.getAliasesName());
            if (StrUtil.isNotBlank(req.getIntroduction())) node.put("introduction", req.getIntroduction());
            if (StrUtil.isNotBlank(req.getGender())) node.put("gender", req.getGender());
            if (StrUtil.isNotBlank(req.getAgeRange())) node.put("age_range", req.getAgeRange());
            if (StrUtil.isNotBlank(req.getRoleLevel())) node.put("role_level", req.getRoleLevel());
            if (StrUtil.isNotBlank(req.getArchetype())) node.put("archetype", req.getArchetype());
            if (StrUtil.isNotBlank(req.getEraPeriod())) node.put("era_period", req.getEraPeriod());
            if (StrUtil.isNotBlank(req.getOccupation())) node.put("occupation", req.getOccupation());
            if (Objects.nonNull(req.getCostumeTier())) node.put("costume_tier", req.getCostumeTier());
            if (StrUtil.isNotBlank(req.getSocialClass())) node.put("social_class", req.getSocialClass());
            if (StrUtil.isNotBlank(req.getPrimaryIdentifier()))
                node.put("primary_identifier", req.getPrimaryIdentifier());
            if (CollectionUtil.isNotEmpty(req.getVisualKeywords())) {
                node.set("visual_keywords", OBJECT_MAPPER.valueToTree(req.getVisualKeywords()));
            }
            if (CollectionUtil.isNotEmpty(req.getPersonalityTags())) {
                node.set("personality_tags", OBJECT_MAPPER.valueToTree(req.getPersonalityTags()));
            }
            if (CollectionUtil.isNotEmpty(req.getSuggestedColors())) {
                node.set("suggested_colors", OBJECT_MAPPER.valueToTree(req.getSuggestedColors()));
            }
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            if (StrUtil.isNotBlank(req.getIntroduction())) node.put("introduction", req.getIntroduction());
            if (StrUtil.isNotBlank(req.getSummary())) node.put("summary", req.getSummary());
            if (StrUtil.isNotBlank(req.getAvailableSlots())) setAvailableSlotsNode(node, req.getAvailableSlots());
            if (Objects.nonNull(req.getHasCrowd())) node.put("has_crowd", req.getHasCrowd());
            if (Objects.nonNull(req.getCrowdDescription())) node.put("crowd_description", req.getCrowdDescription());
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            if (StrUtil.isNotBlank(req.getIntroduction())) node.put("introduction", req.getIntroduction());
            if (StrUtil.isNotBlank(req.getSummary())) node.put("summary", req.getSummary());
        }
        node.put("asset_type", assetType);
        migrateDescriptionToIntroduction(assetType, node);
    }

    private void applyUpdateRequestFieldsToProfileData(
            String assetType, RpsUpdateMainRequest req, com.fasterxml.jackson.databind.node.ObjectNode node) {
        if (StrUtil.isNotBlank(req.getName())) node.put("name", req.getName());
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            if (StrUtil.isNotBlank(req.getAliasesName())) node.put("aliases", req.getAliasesName());
            if (StrUtil.isNotBlank(req.getIntroduction())) node.put("introduction", req.getIntroduction());
            if (StrUtil.isNotBlank(req.getGender())) node.put("gender", req.getGender());
            if (StrUtil.isNotBlank(req.getAgeRange())) node.put("age_range", req.getAgeRange());
            if (StrUtil.isNotBlank(req.getRoleLevel())) node.put("role_level", req.getRoleLevel());
            if (StrUtil.isNotBlank(req.getArchetype())) node.put("archetype", req.getArchetype());
            if (StrUtil.isNotBlank(req.getEraPeriod())) node.put("era_period", req.getEraPeriod());
            if (StrUtil.isNotBlank(req.getOccupation())) node.put("occupation", req.getOccupation());
            if (Objects.nonNull(req.getCostumeTier())) node.put("costume_tier", req.getCostumeTier());
            if (StrUtil.isNotBlank(req.getSocialClass())) node.put("social_class", req.getSocialClass());
            if (StrUtil.isNotBlank(req.getPrimaryIdentifier()))
                node.put("primary_identifier", req.getPrimaryIdentifier());
            if (CollectionUtil.isNotEmpty(req.getVisualKeywords())) {
                node.set("visual_keywords", OBJECT_MAPPER.valueToTree(req.getVisualKeywords()));
            }
            if (CollectionUtil.isNotEmpty(req.getPersonalityTags())) {
                node.set("personality_tags", OBJECT_MAPPER.valueToTree(req.getPersonalityTags()));
            }
            if (CollectionUtil.isNotEmpty(req.getSuggestedColors())) {
                node.set("suggested_colors", OBJECT_MAPPER.valueToTree(req.getSuggestedColors()));
            }
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            if (StrUtil.isNotBlank(req.getIntroduction())) node.put("introduction", req.getIntroduction());
            if (StrUtil.isNotBlank(req.getSummary())) node.put("summary", req.getSummary());
            if (StrUtil.isNotBlank(req.getAvailableSlots())) setAvailableSlotsNode(node, req.getAvailableSlots());
            if (Objects.nonNull(req.getHasCrowd())) node.put("has_crowd", req.getHasCrowd());
            if (Objects.nonNull(req.getCrowdDescription())) node.put("crowd_description", req.getCrowdDescription());
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            if (StrUtil.isNotBlank(req.getIntroduction())) node.put("introduction", req.getIntroduction());
            if (StrUtil.isNotBlank(req.getSummary())) node.put("summary", req.getSummary());
        }
        node.put("asset_type", assetType);
        migrateDescriptionToIntroduction(assetType, node);
    }

    private void setAvailableSlotsNode(com.fasterxml.jackson.databind.node.ObjectNode node, String availableSlotsJson) {
        try {
            JsonNode arr = OBJECT_MAPPER.readTree(availableSlotsJson);
            if (Objects.isNull(arr) || !arr.isArray()) {
                log.info("availableSlots 非 JSON 数组, contentLen={}", StrUtil.length(availableSlotsJson));
                throw new RuntimeException("槽位格式错");
            }
            node.set("available_slots", arr);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.info("availableSlots 写入 profileData 时解析失败: err={}", e.getMessage());
            throw new RuntimeException("槽位格式错");
        }
    }

    private void syncMainColumnsFromProfileData(
            String assetType,
            com.fasterxml.jackson.databind.node.ObjectNode profileNode,
            RightHandRolePropScene entity) {
        String name = readJsonText(profileNode, "name");
        if (StrUtil.isNotBlank(name)) entity.setName(name);

        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            String aliases = readJsonText(profileNode, "aliases");
            if (StrUtil.isNotBlank(aliases)) entity.setAliasesName(aliases);
            String introduction = readJsonText(profileNode, "introduction");
            if (StrUtil.isNotBlank(introduction)) entity.setIntroduction(introduction);
            String gender = readJsonText(profileNode, "gender");
            if (StrUtil.isNotBlank(gender)) entity.setGender(gender);
            String ageRange = readJsonText(profileNode, "age_range");
            if (StrUtil.isNotBlank(ageRange)) entity.setAgeRange(ageRange);
            String roleLevel = readJsonText(profileNode, "role_level");
            if (StrUtil.isNotBlank(roleLevel)) entity.setRoleLevel(roleLevel);
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            String introduction = readJsonText(profileNode, "introduction");
            if (StrUtil.isNotBlank(introduction)) entity.setIntroduction(introduction);
            String summary = readJsonText(profileNode, "summary");
            if (StrUtil.isNotBlank(summary)) entity.setSummary(summary);
            JsonNode slots = profileNode.get("available_slots");
            if (Objects.nonNull(slots) && !slots.isNull()) {
                String slotsStr = slots.isTextual() ? slots.asText() : slots.toString();
                if (StrUtil.isNotBlank(slotsStr)) entity.setAvailableSlots(slotsStr);
            }
            JsonNode crowd = profileNode.get("has_crowd");
            if (Objects.nonNull(crowd) && !crowd.isNull()) {
                if (crowd.isNumber()) {
                    entity.setHasCrowd(crowd.asInt());
                } else if (crowd.isTextual() && StrUtil.isNotBlank(crowd.asText())) {
                    try {
                        entity.setHasCrowd(Integer.parseInt(crowd.asText().trim()));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            if (profileNode.has("crowd_description")
                    && !profileNode.get("crowd_description").isNull()) {
                entity.setCrowdDescription(readJsonText(profileNode, "crowd_description"));
            }
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            String introduction = readJsonText(profileNode, "introduction");
            if (StrUtil.isNotBlank(introduction)) entity.setIntroduction(introduction);
            String summary = readJsonText(profileNode, "summary");
            if (StrUtil.isNotBlank(summary)) entity.setSummary(summary);
        }
    }

    private boolean hasStructuredFields(String assetType, RpsUpdateFormRequest req) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return StrUtil.isNotBlank(req.getDescriptions()) || Objects.nonNull(req.getAppearanceId());
        }
        if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            return StrUtil.isNotBlank(req.getTitle())
                    || StrUtil.isNotBlank(req.getPrompt())
                    || StrUtil.isNotBlank(req.getPromptType())
                    || StrUtil.isNotBlank(req.getAspectRatio())
                    || StrUtil.isNotBlank(req.getImageUsage())
                    || StrUtil.isNotBlank(req.getReference())
                    || Objects.nonNull(req.getViewpoints());
        }
        if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            return StrUtil.isNotBlank(req.getTitle())
                    || StrUtil.isNotBlank(req.getPrompt())
                    || StrUtil.isNotBlank(req.getPromptType());
        }
        return false;
    }

    private boolean hasCreateFormStructuredFields(RpsFormCreateRequest req) {
        if (StrUtil.isNotBlank(req.getDescriptions())) return true;
        if (Objects.nonNull(req.getAppearanceId())) return true;
        if (StrUtil.isNotBlank(req.getSummary())) return true;
        if (StrUtil.isNotBlank(req.getIntroduction())) return true;
        if (Objects.nonNull(req.getHasCrowd())) return true;
        if (Objects.nonNull(req.getCrowdDescription())) return true;
        if (CollectionUtil.isNotEmpty(req.getAvailableSlots())) return true;
        return false;
    }

    private void validateCreateFormStructuredFields(String assetType, RpsFormCreateRequest req) {
        if (StrUtil.isBlank(req.getName())) {
            log.info("form创建校验失败：name为空, assetType={}", assetType);
            throw new RuntimeException("请填写名称");
        }
        if (StrUtil.isBlank(req.getChangeReason())) {
            log.info("form创建校验失败：changeReason为空, assetType={}", assetType);
            throw new RuntimeException("请填写原因");
        }

        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            if (StrUtil.isBlank(req.getDescriptions())) {
                log.info("form创建校验失败：角色descriptions为空");
                throw new RuntimeException("请填写描述");
            }
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            if (StrUtil.isBlank(req.getSummary())) {
                log.info("form创建校验失败：场景summary为空");
                throw new RuntimeException("请填写概要");
            }
            if (StrUtil.isBlank(req.getIntroduction())) {
                log.info("form创建校验失败：场景introduction为空");
                throw new RuntimeException("请填写描述");
            }
            if (Objects.isNull(req.getHasCrowd())) {
                log.info("form创建校验失败：场景hasCrowd为空");
                throw new RuntimeException("请填写人群");
            }
            if (CollectionUtil.isEmpty(req.getAvailableSlots())) {
                log.info("form创建校验失败：场景availableSlots为空");
                throw new RuntimeException("请填写槽位");
            }
            if (Objects.isNull(req.getCrowdDescription())) {
                log.info("form创建校验失败：场景crowdDescription缺失");
                throw new RuntimeException("请填写人群");
            }
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            if (StrUtil.isBlank(req.getSummary())) {
                log.info("form创建校验失败：道具summary为空");
                throw new RuntimeException("请填写概要");
            }
            if (StrUtil.isBlank(req.getIntroduction())) {
                log.info("form创建校验失败：道具introduction为空");
                throw new RuntimeException("请填写描述");
            }
        }
    }

    private void mergeCreateFormFlatFieldsIntoPromptText(
            String assetType, RpsFormCreateRequest req, com.fasterxml.jackson.databind.node.ObjectNode node) {
        if (StrUtil.isNotBlank(req.getName())) node.put("name", req.getName());
        if (StrUtil.isNotBlank(req.getChangeReason())) node.put("changeReason", req.getChangeReason());

        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            if (Objects.nonNull(req.getAppearanceId())) node.put("appearanceId", req.getAppearanceId());
            if (StrUtil.isNotBlank(req.getDescriptions())) node.put("descriptions", req.getDescriptions());
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            if (StrUtil.isNotBlank(req.getSummary())) node.put("summary", req.getSummary());
            if (StrUtil.isNotBlank(req.getIntroduction())) node.put("introduction", req.getIntroduction());
            if (Objects.nonNull(req.getHasCrowd())) node.put("has_crowd", req.getHasCrowd());
            if (Objects.nonNull(req.getCrowdDescription())) node.put("crowd_description", req.getCrowdDescription());
            if (CollectionUtil.isNotEmpty(req.getAvailableSlots())) {
                node.set("available_slots", OBJECT_MAPPER.valueToTree(req.getAvailableSlots()));
            }
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            if (StrUtil.isNotBlank(req.getSummary())) node.put("summary", req.getSummary());
            if (StrUtil.isNotBlank(req.getIntroduction())) node.put("introduction", req.getIntroduction());
        }
    }

    private com.fasterxml.jackson.databind.node.ObjectNode parseStoredFormPromptTextLenient(
            String assetType, Long formId, String storedPromptText) {
        if (StrUtil.isBlank(storedPromptText)) {
            return OBJECT_MAPPER.createObjectNode();
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(storedPromptText);
            if (Objects.isNull(parsed) || !parsed.isObject()) {
                log.info("form.promptText 非 JSON 对象，降级为空对象: formId={}, assetType={}", formId, assetType);
                return OBJECT_MAPPER.createObjectNode();
            }
            return (com.fasterxml.jackson.databind.node.ObjectNode) parsed;
        } catch (Exception e) {
            log.info("form.promptText 解析失败，降级为空对象: formId={}, assetType={}, err={}", formId, assetType, e.getMessage());
            return OBJECT_MAPPER.createObjectNode();
        }
    }

    private void mergeFormFlatFieldsIntoPromptText(
            String assetType, RpsUpdateFormRequest req, com.fasterxml.jackson.databind.node.ObjectNode node) {
        if (StrUtil.isNotBlank(req.getName())) node.put("name", req.getName());
        if (StrUtil.isNotBlank(req.getChangeReason())) node.put("changeReason", req.getChangeReason());

        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            if (Objects.nonNull(req.getAppearanceId())) node.put("appearanceId", req.getAppearanceId());
            if (StrUtil.isNotBlank(req.getDescriptions())) node.put("descriptions", req.getDescriptions());
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            if (StrUtil.isNotBlank(req.getTitle())) node.put("title", req.getTitle());
            if (StrUtil.isNotBlank(req.getPrompt())) node.put("prompt", req.getPrompt());
            if (StrUtil.isNotBlank(req.getPromptType())) node.put("promptType", req.getPromptType());
            if (StrUtil.isNotBlank(req.getAspectRatio())) node.put("aspectRatio", req.getAspectRatio());
            if (StrUtil.isNotBlank(req.getImageUsage())) node.put("imageUsage", req.getImageUsage());
            if (StrUtil.isNotBlank(req.getReference())) node.put("reference", req.getReference());
            if (Objects.nonNull(req.getViewpoints())) {
                node.set("viewpoints", OBJECT_MAPPER.valueToTree(req.getViewpoints()));
            }
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            if (StrUtil.isNotBlank(req.getTitle())) node.put("title", req.getTitle());
            if (StrUtil.isNotBlank(req.getPrompt())) node.put("prompt", req.getPrompt());
            if (StrUtil.isNotBlank(req.getPromptType())) node.put("promptType", req.getPromptType());
        }
    }

    private void normalizeFormPromptText(String assetType, com.fasterxml.jackson.databind.node.ObjectNode node) {
        node.put("assetType", assetType);
        if (!node.has("promptVersion") || node.get("promptVersion").isNull()) {
            node.put("promptVersion", "v2");
        }
    }

    private void syncFormColumnsFromPromptText(
            RpsUpdateFormRequest request, LambdaUpdateWrapper<RightHandRolePropSceneForm> updateWrapper) {
        try {
            JsonNode tree = OBJECT_MAPPER.readTree(request.getPromptText());
            if (Objects.isNull(tree) || !tree.isObject()) {
                return;
            }
            com.fasterxml.jackson.databind.node.ObjectNode ptNode =
                    (com.fasterxml.jackson.databind.node.ObjectNode) tree;
            if (StrUtil.isBlank(request.getName())) {
                String ptName = readJsonText(ptNode, "name");
                if (StrUtil.isNotBlank(ptName)) {
                    updateWrapper.set(RightHandRolePropSceneForm::getName, ptName);
                } else {
                    String ptTitle = readJsonText(ptNode, "title");
                    if (StrUtil.isNotBlank(ptTitle)) {
                        updateWrapper.set(RightHandRolePropSceneForm::getName, ptTitle);
                    }
                }
            }
            if (StrUtil.isBlank(request.getChangeReason())) {
                String ptReason = readJsonText(ptNode, "changeReason");
                if (StrUtil.isNotBlank(ptReason)) {
                    updateWrapper.set(RightHandRolePropSceneForm::getChangeReason, ptReason);
                }
            }
        } catch (Exception e) {
            log.info("promptText 非 JSON 对象，跳过 form 列反解析: formId={}, err={}", request.getId(), e.getMessage());
        }
    }

    private String readJsonText(com.fasterxml.jackson.databind.node.ObjectNode node, String key) {
        JsonNode v = node.get(key);
        if (Objects.isNull(v) || v.isNull()) {
            return "";
        }
        return v.isTextual() ? v.asText() : v.toString();
    }

    private void migrateDescriptionToIntroduction(
            String assetType, com.fasterxml.jackson.databind.node.ObjectNode node) {
        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            return;
        }
        String oldDesc = readJsonText(node, "description");
        String curIntro = readJsonText(node, "introduction");
        if (node.has("description")) {
            node.remove("description");
        }
        if (StrUtil.isBlank(curIntro) && StrUtil.isNotBlank(oldDesc)) {
            node.put("introduction", oldDesc);
        }
    }

    private String extractAvailableSlotsString(com.fasterxml.jackson.databind.node.ObjectNode node) {
        JsonNode slots = node.get("available_slots");
        if (Objects.isNull(slots) || slots.isNull()) {
            return null;
        }
        return slots.isTextual() ? slots.asText() : slots.toString();
    }

    private void validateAvailableSlotsJson(String availableSlots) {
        if (StrUtil.isBlank(availableSlots)) {
            return;
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(availableSlots);
            if (Objects.isNull(parsed) || !parsed.isArray()) {
                log.info("availableSlots 非 JSON 数组, contentLen={}", StrUtil.length(availableSlots));
                throw new RuntimeException("槽位格式错");
            }
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.info("availableSlots 解析失败: err={}", e.getMessage());
            throw new RuntimeException("槽位格式错");
        }
    }

    private RpsAssetVO convertToAssetVO(RightHandRolePropScene entity, List<RpsFormVO> forms) {
        String assetType = entity.getAssetType();
        RpsAssetVO.RpsAssetVOBuilder builder = RpsAssetVO.builder()
                .id(entity.getId())
                .assetType(assetType)
                .createSource(entity.getCreateSource())
                .assetName(entity.getName())
                .introduction(entity.getIntroduction())
                .forms(forms);

        if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
            builder.aliasesName(entity.getAliasesName())
                    .gender(entity.getGender())
                    .ageRange(entity.getAgeRange())
                    .roleLevel(entity.getRoleLevel());
            enrichCharacterProfileFields(builder, entity.getProfileData());
            builder.expectedAppearances(parseJsonArray(entity.getExpectedAppearances()));
        } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
            builder.summary(entity.getSummary())
                    .hasCrowd(entity.getHasCrowd())
                    .crowdDescription(entity.getCrowdDescription());
            builder.availableSlots(parseStringArray(entity.getAvailableSlots()));
        } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
            builder.summary(entity.getSummary());
        }

        return builder.build();
    }

    private void enrichCharacterProfileFields(RpsAssetVO.RpsAssetVOBuilder builder, String profileData) {
        if (StrUtil.isBlank(profileData)) {
            return;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(profileData);
            if (Objects.isNull(root) || !root.isObject()) {
                return;
            }
            setIfPresent(root, "archetype", v -> builder.archetype(v.asText()));
            setIfPresent(root, "era_period", v -> builder.eraPeriod(v.asText()));
            setIfPresent(root, "occupation", v -> builder.occupation(v.asText()));
            setIfPresent(root, "social_class", v -> builder.socialClass(v.asText()));
            setIfPresent(root, "primary_identifier", v -> builder.primaryIdentifier(v.asText()));
            setIfPresent(root, "costume_tier", v -> {
                if (v.isNumber()) builder.costumeTier(v.asInt());
            });
            builder.visualKeywords(parseStringArrayNode(root.get("visual_keywords")));
            builder.personalityTags(parseStringArrayNode(root.get("personality_tags")));
            builder.suggestedColors(parseStringArrayNode(root.get("suggested_colors")));
        } catch (Exception e) {
            log.warn("profileData 解析失败，降级跳过: err={}", e.getMessage());
        }
    }

    private void setIfPresent(JsonNode root, String field, java.util.function.Consumer<JsonNode> consumer) {
        JsonNode node = root.get(field);
        if (Objects.nonNull(node) && !node.isNull() && !node.isMissingNode()) {
            consumer.accept(node);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Object> parseJsonArray(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            JsonNode arr = OBJECT_MAPPER.readTree(json);
            if (Objects.isNull(arr) || !arr.isArray()) {
                return null;
            }
            return OBJECT_MAPPER.convertValue(arr, List.class);
        } catch (Exception e) {
            log.warn("JSON 数组解析失败: err={}", e.getMessage());
            return null;
        }
    }

    private List<String> parseStringArray(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            JsonNode arr = OBJECT_MAPPER.readTree(json);
            return parseStringArrayNode(arr);
        } catch (Exception e) {
            log.warn("字符串数组解析失败: err={}", e.getMessage());
            return null;
        }
    }

    private List<String> parseStringArrayNode(JsonNode arrNode) {
        if (Objects.isNull(arrNode) || !arrNode.isArray()) {
            return null;
        }
        List<String> result = new ArrayList<>();
        for (JsonNode n : arrNode) {
            String s = n.asText("");
            if (StrUtil.isNotBlank(s)) {
                result.add(s);
            }
        }
        return result;
    }

    private RpsFormVO convertToFormVO(RightHandRolePropSceneForm form, String assetType) {
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> imgQuery = Wrappers.lambdaQuery();
        imgQuery.eq(RightHandRolePropSceneFormImage::getFormId, form.getId());
        imgQuery.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        imgQuery.orderByAsc(RightHandRolePropSceneFormImage::getSortOrder);
        imgQuery.orderByAsc(RightHandRolePropSceneFormImage::getCreateTime);
        List<RightHandRolePropSceneFormImage> imgs = rpsFormImageService.list(imgQuery);
        return convertToFormVO(form, CollectionUtil.isNotEmpty(imgs) ? imgs : new ArrayList<>(), assetType);
    }

    private RpsFormVO convertToFormVO(
            RightHandRolePropSceneForm form, List<RightHandRolePropSceneFormImage> imgs, String assetType) {
        String imageUrl = null;
        Long currentImageId = null;
        if (CollectionUtil.isNotEmpty(imgs)) {
            for (RightHandRolePropSceneFormImage i : imgs) {
                if (Objects.nonNull(i.getIsUse()) && i.getIsUse() == 1) {
                    imageUrl = i.getImageUrl();
                    currentImageId = i.getId();
                    break;
                }
            }
            if (StrUtil.isBlank(imageUrl)) {
                RightHandRolePropSceneFormImage latest = imgs.get(imgs.size() - 1);
                imageUrl = latest.getImageUrl();
            }
        }

        int variantCount = parsePromptVariantCount(form.getPromptText());
        boolean canAutoGen = StrUtil.isNotBlank(form.getPromptText()) && variantCount > 0;

        List<RpsFormImageVO> imageVOs = new ArrayList<>();
        if (CollectionUtil.isNotEmpty(imgs)) {
            for (RightHandRolePropSceneFormImage i : imgs) {
                imageVOs.add(RpsFormImageVO.builder()
                        .id(i.getId())
                        .name(i.getName())
                        .imageUrl(i.getImageUrl())
                        .sourceType(i.getSourceType())
                        .descriptionIndex(i.getDescriptionIndex())
                        .isUse(i.getIsUse())
                        .imageStatus(i.getImageStatus())
                        .referenceImages(deserializeReferenceImages(i.getReferenceImages()))
                        .build());
            }
        }

        RpsFormVO.RpsFormVOBuilder builder = RpsFormVO.builder()
                .id(form.getId())
                .assetType(assetType)
                .name(form.getName())
                .changeReason(form.getChangeReason())
                .createSource(form.getCreateSource())
                .imageUrl(imageUrl)
                .visualDescStatus(form.getVisualDescStatus())
                .canAutoGenerateImage(canAutoGen)
                .promptVariantCount(variantCount)
                .imageCount(imageVOs.size())
                .currentImageId(currentImageId)
                .images(imageVOs);

        enrichFormPromptFields(builder, form.getPromptText(), assetType);

        return builder.build();
    }

    private void enrichFormPromptFields(RpsFormVO.RpsFormVOBuilder builder, String promptText, String assetType) {
        if (StrUtil.isBlank(promptText)) {
            return;
        }
        try {
            JsonNode parsed = OBJECT_MAPPER.readTree(promptText);
            JsonNode root = Objects.nonNull(parsed) && parsed.isArray() && !parsed.isEmpty() ? parsed.get(0) : parsed;
            if (Objects.isNull(root) || !root.isObject()) {
                return;
            }
            if (Objects.equals(ASSET_TYPE_CHARACTER, assetType)) {
                setIfPresent(root, "descriptions", v -> builder.descriptions(v.asText()));
                setIfPresent(root, "appearanceId", v -> {
                    if (v.isNumber()) builder.appearanceId(v.asInt());
                });
                setIfPresent(root, "appearance_id", v -> {
                    if (v.isNumber()) builder.appearanceId(v.asInt());
                });
            } else if (Objects.equals(ASSET_TYPE_SCENE, assetType)) {
                setIfPresent(root, "prompt", v -> builder.prompt(v.asText()));
                setIfPresent(root, "summary", v -> builder.summary(v.asText()));
                setIfPresent(root, "introduction", v -> builder.introduction(v.asText()));
                setIfPresent(root, "hasCrowd", v -> {
                    if (v.isNumber()) builder.hasCrowd(v.asInt());
                });
                setIfPresent(root, "has_crowd", v -> {
                    if (v.isNumber()) builder.hasCrowd(v.asInt());
                });
                setIfPresent(root, "crowdDescription", v -> builder.crowdDescription(v.asText()));
                setIfPresent(root, "crowd_description", v -> builder.crowdDescription(v.asText()));
                JsonNode slotsNode =
                        root.has("availableSlots") ? root.get("availableSlots") : root.get("available_slots");
                builder.availableSlots(parseStringArrayNode(slotsNode));
            } else if (Objects.equals(ASSET_TYPE_PROP, assetType)) {
                setIfPresent(root, "prompt", v -> builder.prompt(v.asText()));
                setIfPresent(root, "summary", v -> builder.summary(v.asText()));
                setIfPresent(root, "introduction", v -> builder.introduction(v.asText()));
            }
        } catch (Exception e) {
            log.warn("promptText 解析失败，降级跳过: formAssetType={}, err={}", assetType, e.getMessage());
        }
    }

    private int parsePromptVariantCount(String promptText) {
        if (StrUtil.isBlank(promptText)) {
            return 0;
        }
        return 1;
    }

    private List<String> deserializeReferenceImages(String json) {
        if (StrUtil.isBlank(json)) {
            return null;
        }
        try {
            JsonNode arr = OBJECT_MAPPER.readTree(json);
            if (!arr.isArray()) {
                return null;
            }
            List<String> out = new ArrayList<>();
            for (JsonNode n : arr) {
                String s = n.asText("");
                if (StrUtil.isNotBlank(s)) {
                    out.add(s);
                }
            }
            return out;
        } catch (Exception e) {
            log.warn("reference_images 解析失败: err={}", e.getMessage());
            return null;
        }
    }
}

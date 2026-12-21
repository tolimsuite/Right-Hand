package cn.tolim.righthand.application.core.asset.center.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.asset.center.dto.AssetCenterCategoryTreeRequest;
import cn.tolim.righthand.application.core.asset.center.dto.AssetCenterDetailRequest;
import cn.tolim.righthand.application.core.asset.center.dto.AssetCenterListRequest;
import cn.tolim.righthand.application.core.asset.center.service.IAssetCenterService;
import cn.tolim.righthand.application.core.asset.center.vo.AssetCenterCategoryVO;
import cn.tolim.righthand.application.core.asset.center.vo.AssetCenterDetailVO;
import cn.tolim.righthand.application.core.asset.center.vo.AssetCenterEpisodeVO;
import cn.tolim.righthand.application.core.asset.center.vo.AssetCenterItemVO;
import cn.tolim.righthand.application.core.asset.center.vo.AssetCenterProjectVO;
import cn.tolim.righthand.application.core.enums.AssetCenterCategoryEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicScriptService;
import cn.tolim.righthand.application.core.platform.service.IRightHandEpisodeEditorService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AssetCenterServiceImpl implements IAssetCenterService {

    private static final String DEL_FLAG_NORMAL = "0";
    private static final String PROJECT_TYPE_MOVIE = "movie";
    private static final Long MOVIE_EPISODE_ID = 0L;
    private static final String MOVIE_EPISODE_NAME = "全剧集";

    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String ASSET_TYPE_SCENE = "scene";
    private static final String ASSET_TYPE_PROP = "prop";

    private static final List<String> GEN_IMAGE_TYPES = List.of("image", "grid");
    private static final List<String> GEN_VIDEO_TYPES = List.of("i2v", "multi", "edge", "upload_video", "compose");
    private static final Integer GEN_STATUS_SUCCESS = 1;
    private static final String AUDIO_STATUS_SUCCEEDED = "SUCCEEDED";

    private static final int DEFAULT_PAGE_NUM = 1;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MIX_MAX_WINDOW = 2000;
    private static final int MAIN_ID_LIMIT = 2000;
    private static final int TREE_DEFAULT_PAGE_SIZE = 10;
    private static final int TREE_MAX_PAGE_SIZE = 50;

    @Resource
    private IRightHandComicProjectService rightHandComicProjectService;

    @Resource
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Resource
    private IRightHandComicScriptService rightHandComicScriptService;

    @Resource
    private IRightHandRolePropSceneService rightHandRolePropSceneService;

    @Resource
    private IRightHandRolePropSceneFormService rightHandRolePropSceneFormService;

    @Resource
    private IRightHandRolePropSceneFormImageService rightHandRolePropSceneFormImageService;

    @Resource
    private IRightHandStoryboardService rightHandStoryboardService;

    @Resource
    private IRightHandGenRecordService rightHandGenRecordService;

    @Resource
    private IRightHandAudioRecordService rightHandAudioRecordService;

    @Resource
    private IRightHandEpisodeEditorService rightHandEpisodeEditorService;

    @Override
    public Map<String, Object> categoryTree(AssetCenterCategoryTreeRequest request, Long userId) {
        if (Objects.isNull(request)) {
            request = new AssetCenterCategoryTreeRequest();
        }
        int pageNum = Objects.isNull(request.getPageNum()) || request.getPageNum() < 1
                ? DEFAULT_PAGE_NUM
                : request.getPageNum();
        int pageSize = Objects.isNull(request.getPageSize()) || request.getPageSize() < 1
                ? TREE_DEFAULT_PAGE_SIZE
                : Math.min(request.getPageSize(), TREE_MAX_PAGE_SIZE);

        LambdaQueryWrapper<RightHandComicProject> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandComicProject::getId,
                RightHandComicProject::getProjectName,
                RightHandComicProject::getProjectType);
        wrapper.eq(RightHandComicProject::getUserId, userId);
        wrapper.eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL);
        String keyword = Objects.isNull(request.getKeyword())
                ? null
                : request.getKeyword().trim();
        if (StrUtil.isNotBlank(keyword)) {
            wrapper.like(RightHandComicProject::getProjectName, keyword);
        }
        wrapper.orderByDesc(RightHandComicProject::getCreateTime);

        Page<RightHandComicProject> page = rightHandComicProjectService.page(new Page<>(pageNum, pageSize), wrapper);
        List<RightHandComicProject> projects = page.getRecords();

        List<AssetCenterCategoryVO> fixedCategories = buildFixedCategories();

        Map<Long, List<RightHandComicEpisode>> episodeMap = batchLoadEpisodes(projects, userId);

        List<AssetCenterProjectVO> projectList = new ArrayList<>();
        for (RightHandComicProject project : projects) {
            List<AssetCenterEpisodeVO> episodes = new ArrayList<>();
            if (Objects.equals(PROJECT_TYPE_MOVIE, project.getProjectType())) {
                episodes.add(AssetCenterEpisodeVO.builder()
                        .episodeId(MOVIE_EPISODE_ID)
                        .episodeName(MOVIE_EPISODE_NAME)
                        .categories(fixedCategories)
                        .build());
            } else {
                List<RightHandComicEpisode> eps = episodeMap.getOrDefault(project.getId(), new ArrayList<>());
                for (RightHandComicEpisode ep : eps) {
                    episodes.add(AssetCenterEpisodeVO.builder()
                            .episodeId(ep.getId())
                            .episodeName(ep.getComicTitle())
                            .categories(fixedCategories)
                            .build());
                }
            }
            projectList.add(AssetCenterProjectVO.builder()
                    .projectId(project.getId())
                    .projectName(project.getProjectName())
                    .projectType(project.getProjectType())
                    .episodes(episodes)
                    .build());
        }

        Map<String, Object> data = new HashMap<>();
        data.put("total", page.getTotal());
        data.put("pageNum", page.getCurrent());
        data.put("pageSize", page.getSize());
        data.put("list", projectList);
        return data;
    }

    private List<AssetCenterCategoryVO> buildFixedCategories() {
        List<AssetCenterCategoryVO> list = new ArrayList<>();
        for (AssetCenterCategoryEnum item : AssetCenterCategoryEnum.values()) {
            list.add(new AssetCenterCategoryVO(item.getCode(), item.getName()));
        }
        return list;
    }

    private Map<Long, List<RightHandComicEpisode>> batchLoadEpisodes(
            List<RightHandComicProject> projects, Long userId) {
        Map<Long, List<RightHandComicEpisode>> map = new HashMap<>();
        List<Long> seriesProjectIds = new ArrayList<>();
        for (RightHandComicProject p : projects) {
            if (!Objects.equals(PROJECT_TYPE_MOVIE, p.getProjectType())) {
                seriesProjectIds.add(p.getId());
            }
        }
        if (CollectionUtil.isEmpty(seriesProjectIds)) {
            return map;
        }
        LambdaQueryWrapper<RightHandComicEpisode> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandComicEpisode::getId,
                RightHandComicEpisode::getComicTitle,
                RightHandComicEpisode::getEpisodeNo,
                RightHandComicEpisode::getProjectId);
        wrapper.in(RightHandComicEpisode::getProjectId, seriesProjectIds);
        wrapper.eq(RightHandComicEpisode::getUserId, userId);
        wrapper.eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.orderByAsc(RightHandComicEpisode::getEpisodeNo);
        List<RightHandComicEpisode> all = rightHandComicEpisodeService.list(wrapper);
        for (RightHandComicEpisode ep : all) {
            map.computeIfAbsent(ep.getProjectId(), k -> new ArrayList<>()).add(ep);
        }
        return map;
    }

    @Override
    public Map<String, Object> listAssets(AssetCenterListRequest request, Long userId) {
        if (Objects.isNull(request)) {
            request = new AssetCenterListRequest();
        }
        int pageNum = Objects.isNull(request.getPageNum()) || request.getPageNum() < 1
                ? DEFAULT_PAGE_NUM
                : request.getPageNum();
        int pageSize = Objects.isNull(request.getPageSize()) || request.getPageSize() < 1
                ? DEFAULT_PAGE_SIZE
                : Math.min(request.getPageSize(), MAX_PAGE_SIZE);
        int from = (pageNum - 1) * pageSize;

        Long projectId = request.getProjectId();
        Long episodeId = request.getEpisodeId();
        String categoryCode = Objects.isNull(request.getCategoryCode())
                ? null
                : request.getCategoryCode().trim();

        Map<String, Object> data = new HashMap<>();
        data.put("pageNum", pageNum);
        data.put("pageSize", pageSize);

        if (StrUtil.isNotBlank(categoryCode)) {
            if (!AssetCenterCategoryEnum.isValid(categoryCode)) {
                log.error(Messages.get(
                        "log.application_core.asset.center.service.impl.asset_center_service_impl.1",
                        userId,
                        categoryCode));
                throw new ServiceException(
                        Messages.get("error.application_core.asset.center.service.impl.asset_center_service_impl.1"));
            }
            Map<String, List<Long>> mainIdCache = new HashMap<>();
            long total = countByCategory(categoryCode, projectId, episodeId, userId, mainIdCache);
            List<AssetCenterItemVO> list = (from >= total)
                    ? new ArrayList<>()
                    : queryByCategory(categoryCode, projectId, episodeId, userId, from, pageSize, mainIdCache);
            data.put("total", total);
            data.put("list", list);
            return data;
        }

        int window = Math.min(from + pageSize, MIX_MAX_WINDOW);
        long total = 0L;
        List<AssetCenterItemVO> candidates = new ArrayList<>();
        Map<String, List<Long>> mainIdCache = new HashMap<>();
        for (String code : AssetCenterCategoryEnum.codes()) {
            long cnt = countByCategory(code, projectId, episodeId, userId, mainIdCache);
            total += cnt;
            if (cnt > 0) {
                candidates.addAll(queryByCategory(code, projectId, episodeId, userId, 0, window, mainIdCache));
            }
        }
        candidates.sort(
                Comparator.comparing(AssetCenterItemVO::getCreateTime, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(AssetCenterItemVO::getId, Comparator.nullsLast(Comparator.naturalOrder()))
                        .reversed());

        List<AssetCenterItemVO> list;
        if (from >= candidates.size()) {
            list = new ArrayList<>();
        } else {
            int to = Math.min(from + pageSize, candidates.size());
            list = new ArrayList<>(candidates.subList(from, to));
        }
        data.put("total", total);
        data.put("list", list);
        return data;
    }

    private long countByCategory(
            String code, Long projectId, Long episodeId, Long userId, Map<String, List<Long>> mainIdCache) {
        AssetCenterCategoryEnum cat = AssetCenterCategoryEnum.getByCode(code);
        if (Objects.isNull(cat)) {
            return 0L;
        }
        switch (cat) {
            case SCRIPT:
                return countScript(projectId, episodeId, userId);
            case ROLE:
                return countRps(ASSET_TYPE_CHARACTER, projectId, episodeId, userId);
            case SCENE:
                return countRps(ASSET_TYPE_SCENE, projectId, episodeId, userId);
            case PROP:
                return countRps(ASSET_TYPE_PROP, projectId, episodeId, userId);
            case ROLE_SETTING:
                return countForm(ASSET_TYPE_CHARACTER, projectId, episodeId, userId, mainIdCache);
            case SCENE_SETTING:
                return countForm(ASSET_TYPE_SCENE, projectId, episodeId, userId, mainIdCache);
            case PROP_SETTING:
                return countForm(ASSET_TYPE_PROP, projectId, episodeId, userId, mainIdCache);
            case ROLE_IMAGE:
                return countFormImage(ASSET_TYPE_CHARACTER, projectId, episodeId, userId, mainIdCache);
            case SCENE_IMAGE:
                return countFormImage(ASSET_TYPE_SCENE, projectId, episodeId, userId, mainIdCache);
            case PROP_IMAGE:
                return countFormImage(ASSET_TYPE_PROP, projectId, episodeId, userId, mainIdCache);
            case STORYBOARD_SCRIPT:
                return countStoryboard(projectId, episodeId, userId);
            case STORYBOARD_IMAGE:
                return countGen(GEN_IMAGE_TYPES, projectId, episodeId, userId);
            case STORYBOARD_VIDEO:
                return countGen(GEN_VIDEO_TYPES, projectId, episodeId, userId);
            case DUBBING:
                return countAudio(projectId, episodeId, userId);
            case PREVIEW_VIDEO:
                return countEditor(projectId, episodeId, userId);
            default:
                return 0L;
        }
    }

    private List<AssetCenterItemVO> queryByCategory(
            String code,
            Long projectId,
            Long episodeId,
            Long userId,
            int offset,
            int limit,
            Map<String, List<Long>> mainIdCache) {
        AssetCenterCategoryEnum cat = AssetCenterCategoryEnum.getByCode(code);
        if (Objects.isNull(cat)) {
            return new ArrayList<>();
        }
        switch (cat) {
            case SCRIPT:
                return queryScript(cat, projectId, episodeId, userId, offset, limit);
            case ROLE:
                return queryRps(cat, ASSET_TYPE_CHARACTER, projectId, episodeId, userId, offset, limit);
            case SCENE:
                return queryRps(cat, ASSET_TYPE_SCENE, projectId, episodeId, userId, offset, limit);
            case PROP:
                return queryRps(cat, ASSET_TYPE_PROP, projectId, episodeId, userId, offset, limit);
            case ROLE_SETTING:
                return queryForm(cat, ASSET_TYPE_CHARACTER, projectId, episodeId, userId, offset, limit, mainIdCache);
            case SCENE_SETTING:
                return queryForm(cat, ASSET_TYPE_SCENE, projectId, episodeId, userId, offset, limit, mainIdCache);
            case PROP_SETTING:
                return queryForm(cat, ASSET_TYPE_PROP, projectId, episodeId, userId, offset, limit, mainIdCache);
            case ROLE_IMAGE:
                return queryFormImage(
                        cat, ASSET_TYPE_CHARACTER, projectId, episodeId, userId, offset, limit, mainIdCache);
            case SCENE_IMAGE:
                return queryFormImage(cat, ASSET_TYPE_SCENE, projectId, episodeId, userId, offset, limit, mainIdCache);
            case PROP_IMAGE:
                return queryFormImage(cat, ASSET_TYPE_PROP, projectId, episodeId, userId, offset, limit, mainIdCache);
            case STORYBOARD_SCRIPT:
                return queryStoryboard(cat, projectId, episodeId, userId, offset, limit);
            case STORYBOARD_IMAGE:
                return queryGen(cat, GEN_IMAGE_TYPES, projectId, episodeId, userId, offset, limit);
            case STORYBOARD_VIDEO:
                return queryGen(cat, GEN_VIDEO_TYPES, projectId, episodeId, userId, offset, limit);
            case DUBBING:
                return queryAudio(cat, projectId, episodeId, userId, offset, limit);
            case PREVIEW_VIDEO:
                return queryEditor(cat, projectId, episodeId, userId, offset, limit);
            default:
                return new ArrayList<>();
        }
    }

    private String limitOffset(int offset, int limit) {
        return "LIMIT " + limit + " OFFSET " + offset;
    }

    private List<Long> mainAssetIds(String assetType, Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandRolePropScene> wrapper = Wrappers.lambdaQuery();
        wrapper.select(RightHandRolePropScene::getId);
        wrapper.eq(RightHandRolePropScene::getUserId, userId);
        wrapper.eq(RightHandRolePropScene::getAssetType, assetType);
        wrapper.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(Objects.nonNull(projectId), RightHandRolePropScene::getProjectId, projectId);
        wrapper.in(Objects.nonNull(episodeId) && episodeId > 0L, RightHandRolePropScene::getEpisodeId, 0L, episodeId);
        wrapper.eq(Objects.nonNull(episodeId) && episodeId <= 0L, RightHandRolePropScene::getEpisodeId, episodeId);
        wrapper.orderByAsc(RightHandRolePropScene::getId);
        wrapper.last("LIMIT " + MAIN_ID_LIMIT);
        List<RightHandRolePropScene> list = rightHandRolePropSceneService.list(wrapper);
        List<Long> ids = new ArrayList<>();
        for (RightHandRolePropScene r : list) {
            ids.add(r.getId());
        }
        return ids;
    }

    private List<Long> resolveMainIds(
            String assetType, Long projectId, Long episodeId, Long userId, Map<String, List<Long>> cache) {
        if (Objects.isNull(cache)) {
            return mainAssetIds(assetType, projectId, episodeId, userId);
        }
        return cache.computeIfAbsent(assetType, k -> mainAssetIds(assetType, projectId, episodeId, userId));
    }

    private long countScript(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandComicScript> w = Wrappers.lambdaQuery();
        w.eq(RightHandComicScript::getUserId, userId);
        w.eq(RightHandComicScript::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandComicScript::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandComicScript::getEpisodeId, episodeId);
        return rightHandComicScriptService.count(w);
    }

    private List<AssetCenterItemVO> queryScript(
            AssetCenterCategoryEnum cat, Long projectId, Long episodeId, Long userId, int offset, int limit) {
        LambdaQueryWrapper<RightHandComicScript> w = Wrappers.lambdaQuery();
        w.select(
                RightHandComicScript::getId,
                RightHandComicScript::getComicVersion,
                RightHandComicScript::getProjectId,
                RightHandComicScript::getEpisodeId,
                RightHandComicScript::getCreateTime);
        w.eq(RightHandComicScript::getUserId, userId);
        w.eq(RightHandComicScript::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandComicScript::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandComicScript::getEpisodeId, episodeId);
        w.orderByDesc(RightHandComicScript::getCreateTime).orderByDesc(RightHandComicScript::getId);
        w.last(limitOffset(offset, limit));
        List<AssetCenterItemVO> result = new ArrayList<>();
        for (RightHandComicScript s : rightHandComicScriptService.list(w)) {
            String name = Objects.isNull(s.getComicVersion()) ? "剧本" : "剧本 v" + s.getComicVersion();
            result.add(item(cat, s.getId(), name, null, s.getProjectId(), s.getEpisodeId(), s.getCreateTime()));
        }
        return result;
    }

    private long countRps(String assetType, Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandRolePropScene> w = Wrappers.lambdaQuery();
        w.eq(RightHandRolePropScene::getUserId, userId);
        w.eq(RightHandRolePropScene::getAssetType, assetType);
        w.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandRolePropScene::getProjectId, projectId);
        w.in(Objects.nonNull(episodeId) && episodeId > 0L, RightHandRolePropScene::getEpisodeId, 0L, episodeId);
        w.eq(Objects.nonNull(episodeId) && episodeId <= 0L, RightHandRolePropScene::getEpisodeId, episodeId);
        return rightHandRolePropSceneService.count(w);
    }

    private List<AssetCenterItemVO> queryRps(
            AssetCenterCategoryEnum cat,
            String assetType,
            Long projectId,
            Long episodeId,
            Long userId,
            int offset,
            int limit) {
        LambdaQueryWrapper<RightHandRolePropScene> w = Wrappers.lambdaQuery();
        w.select(
                RightHandRolePropScene::getId,
                RightHandRolePropScene::getName,
                RightHandRolePropScene::getProjectId,
                RightHandRolePropScene::getEpisodeId,
                RightHandRolePropScene::getCreateTime);
        w.eq(RightHandRolePropScene::getUserId, userId);
        w.eq(RightHandRolePropScene::getAssetType, assetType);
        w.eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandRolePropScene::getProjectId, projectId);
        w.in(Objects.nonNull(episodeId) && episodeId > 0L, RightHandRolePropScene::getEpisodeId, 0L, episodeId);
        w.eq(Objects.nonNull(episodeId) && episodeId <= 0L, RightHandRolePropScene::getEpisodeId, episodeId);
        w.orderByDesc(RightHandRolePropScene::getCreateTime).orderByDesc(RightHandRolePropScene::getId);
        w.last(limitOffset(offset, limit));
        List<AssetCenterItemVO> result = new ArrayList<>();
        for (RightHandRolePropScene r : rightHandRolePropSceneService.list(w)) {
            result.add(item(cat, r.getId(), r.getName(), null, r.getProjectId(), r.getEpisodeId(), r.getCreateTime()));
        }
        return result;
    }

    private long countForm(
            String mainAssetType, Long projectId, Long episodeId, Long userId, Map<String, List<Long>> mainIdCache) {
        List<Long> ids = resolveMainIds(mainAssetType, projectId, episodeId, userId, mainIdCache);
        if (CollectionUtil.isEmpty(ids)) {
            return 0L;
        }
        LambdaQueryWrapper<RightHandRolePropSceneForm> w = Wrappers.lambdaQuery();
        w.eq(RightHandRolePropSceneForm::getUserId, userId);
        w.in(RightHandRolePropSceneForm::getAssetId, ids);
        w.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandRolePropSceneForm::getProjectId, projectId);
        w.in(Objects.nonNull(episodeId) && episodeId > 0L, RightHandRolePropSceneForm::getEpisodeId, 0L, episodeId);
        w.eq(Objects.nonNull(episodeId) && episodeId <= 0L, RightHandRolePropSceneForm::getEpisodeId, episodeId);
        return rightHandRolePropSceneFormService.count(w);
    }

    private List<AssetCenterItemVO> queryForm(
            AssetCenterCategoryEnum cat,
            String mainAssetType,
            Long projectId,
            Long episodeId,
            Long userId,
            int offset,
            int limit,
            Map<String, List<Long>> mainIdCache) {
        List<Long> ids = resolveMainIds(mainAssetType, projectId, episodeId, userId, mainIdCache);
        if (CollectionUtil.isEmpty(ids)) {
            return new ArrayList<>();
        }
        LambdaQueryWrapper<RightHandRolePropSceneForm> w = Wrappers.lambdaQuery();
        w.select(
                RightHandRolePropSceneForm::getId,
                RightHandRolePropSceneForm::getName,
                RightHandRolePropSceneForm::getProjectId,
                RightHandRolePropSceneForm::getEpisodeId,
                RightHandRolePropSceneForm::getCreateTime);
        w.eq(RightHandRolePropSceneForm::getUserId, userId);
        w.in(RightHandRolePropSceneForm::getAssetId, ids);
        w.eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandRolePropSceneForm::getProjectId, projectId);
        w.in(Objects.nonNull(episodeId) && episodeId > 0L, RightHandRolePropSceneForm::getEpisodeId, 0L, episodeId);
        w.eq(Objects.nonNull(episodeId) && episodeId <= 0L, RightHandRolePropSceneForm::getEpisodeId, episodeId);
        w.orderByDesc(RightHandRolePropSceneForm::getCreateTime).orderByDesc(RightHandRolePropSceneForm::getId);
        w.last(limitOffset(offset, limit));
        List<AssetCenterItemVO> result = new ArrayList<>();
        for (RightHandRolePropSceneForm f : rightHandRolePropSceneFormService.list(w)) {
            result.add(item(cat, f.getId(), f.getName(), null, f.getProjectId(), f.getEpisodeId(), f.getCreateTime()));
        }
        return result;
    }

    private long countFormImage(
            String mainAssetType, Long projectId, Long episodeId, Long userId, Map<String, List<Long>> mainIdCache) {
        List<Long> ids = resolveMainIds(mainAssetType, projectId, episodeId, userId, mainIdCache);
        if (CollectionUtil.isEmpty(ids)) {
            return 0L;
        }
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> w = Wrappers.lambdaQuery();
        w.eq(RightHandRolePropSceneFormImage::getUserId, userId);
        w.in(RightHandRolePropSceneFormImage::getAssetId, ids);
        w.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandRolePropSceneFormImage::getProjectId, projectId);
        w.in(
                Objects.nonNull(episodeId) && episodeId > 0L,
                RightHandRolePropSceneFormImage::getEpisodeId,
                0L,
                episodeId);
        w.eq(Objects.nonNull(episodeId) && episodeId <= 0L, RightHandRolePropSceneFormImage::getEpisodeId, episodeId);
        return rightHandRolePropSceneFormImageService.count(w);
    }

    private List<AssetCenterItemVO> queryFormImage(
            AssetCenterCategoryEnum cat,
            String mainAssetType,
            Long projectId,
            Long episodeId,
            Long userId,
            int offset,
            int limit,
            Map<String, List<Long>> mainIdCache) {
        List<Long> ids = resolveMainIds(mainAssetType, projectId, episodeId, userId, mainIdCache);
        if (CollectionUtil.isEmpty(ids)) {
            return new ArrayList<>();
        }
        LambdaQueryWrapper<RightHandRolePropSceneFormImage> w = Wrappers.lambdaQuery();
        w.select(
                RightHandRolePropSceneFormImage::getId,
                RightHandRolePropSceneFormImage::getName,
                RightHandRolePropSceneFormImage::getImageUrl,
                RightHandRolePropSceneFormImage::getProjectId,
                RightHandRolePropSceneFormImage::getEpisodeId,
                RightHandRolePropSceneFormImage::getCreateTime);
        w.eq(RightHandRolePropSceneFormImage::getUserId, userId);
        w.in(RightHandRolePropSceneFormImage::getAssetId, ids);
        w.eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandRolePropSceneFormImage::getProjectId, projectId);
        w.in(
                Objects.nonNull(episodeId) && episodeId > 0L,
                RightHandRolePropSceneFormImage::getEpisodeId,
                0L,
                episodeId);
        w.eq(Objects.nonNull(episodeId) && episodeId <= 0L, RightHandRolePropSceneFormImage::getEpisodeId, episodeId);
        w.orderByDesc(RightHandRolePropSceneFormImage::getCreateTime)
                .orderByDesc(RightHandRolePropSceneFormImage::getId);
        w.last(limitOffset(offset, limit));
        List<AssetCenterItemVO> result = new ArrayList<>();
        for (RightHandRolePropSceneFormImage img : rightHandRolePropSceneFormImageService.list(w)) {
            result.add(item(
                    cat,
                    img.getId(),
                    img.getName(),
                    img.getImageUrl(),
                    img.getProjectId(),
                    img.getEpisodeId(),
                    img.getCreateTime()));
        }
        return result;
    }

    private long countStoryboard(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandStoryboard> w = Wrappers.lambdaQuery();
        w.eq(RightHandStoryboard::getUserId, userId);
        w.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandStoryboard::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandStoryboard::getEpisodeId, episodeId);
        return rightHandStoryboardService.count(w);
    }

    private List<AssetCenterItemVO> queryStoryboard(
            AssetCenterCategoryEnum cat, Long projectId, Long episodeId, Long userId, int offset, int limit) {
        LambdaQueryWrapper<RightHandStoryboard> w = Wrappers.lambdaQuery();
        w.select(
                RightHandStoryboard::getId,
                RightHandStoryboard::getTitle,
                RightHandStoryboard::getSortOrder,
                RightHandStoryboard::getProjectId,
                RightHandStoryboard::getEpisodeId,
                RightHandStoryboard::getCreateTime);
        w.eq(RightHandStoryboard::getUserId, userId);
        w.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandStoryboard::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandStoryboard::getEpisodeId, episodeId);
        w.orderByDesc(RightHandStoryboard::getCreateTime).orderByDesc(RightHandStoryboard::getId);
        w.last(limitOffset(offset, limit));
        List<AssetCenterItemVO> result = new ArrayList<>();
        for (RightHandStoryboard s : rightHandStoryboardService.list(w)) {
            String name = StrUtil.isNotBlank(s.getTitle())
                    ? s.getTitle()
                    : ("分镜" + (Objects.isNull(s.getSortOrder()) ? "" : s.getSortOrder()));
            result.add(item(cat, s.getId(), name, null, s.getProjectId(), s.getEpisodeId(), s.getCreateTime()));
        }
        return result;
    }

    private long countGen(List<String> genTypes, Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandGenRecord> w = Wrappers.lambdaQuery();
        w.eq(RightHandGenRecord::getUserId, userId);
        w.in(RightHandGenRecord::getGenType, genTypes);
        w.eq(RightHandGenRecord::getStatus, GEN_STATUS_SUCCESS);
        w.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandGenRecord::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandGenRecord::getEpisodeId, episodeId);
        return rightHandGenRecordService.count(w);
    }

    private List<AssetCenterItemVO> queryGen(
            AssetCenterCategoryEnum cat,
            List<String> genTypes,
            Long projectId,
            Long episodeId,
            Long userId,
            int offset,
            int limit) {
        boolean isVideo = GEN_VIDEO_TYPES.equals(genTypes);
        LambdaQueryWrapper<RightHandGenRecord> w = Wrappers.lambdaQuery();
        w.select(
                RightHandGenRecord::getId,
                RightHandGenRecord::getFileUrl,
                RightHandGenRecord::getProjectId,
                RightHandGenRecord::getEpisodeId,
                RightHandGenRecord::getCreateTime);
        w.eq(RightHandGenRecord::getUserId, userId);
        w.in(RightHandGenRecord::getGenType, genTypes);
        w.eq(RightHandGenRecord::getStatus, GEN_STATUS_SUCCESS);
        w.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandGenRecord::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandGenRecord::getEpisodeId, episodeId);
        w.orderByDesc(RightHandGenRecord::getCreateTime).orderByDesc(RightHandGenRecord::getId);
        w.last(limitOffset(offset, limit));
        List<AssetCenterItemVO> result = new ArrayList<>();
        for (RightHandGenRecord g : rightHandGenRecordService.list(w)) {
            String name = (isVideo ? "分镜视频#" : "分镜图#") + g.getId();
            result.add(
                    item(cat, g.getId(), name, g.getFileUrl(), g.getProjectId(), g.getEpisodeId(), g.getCreateTime()));
        }
        return result;
    }

    private long countAudio(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandAudioRecord> w = Wrappers.lambdaQuery();
        w.eq(RightHandAudioRecord::getUserId, userId);
        w.eq(RightHandAudioRecord::getStatus, AUDIO_STATUS_SUCCEEDED);
        w.eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandAudioRecord::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandAudioRecord::getEpisodeId, episodeId);
        return rightHandAudioRecordService.count(w);
    }

    private List<AssetCenterItemVO> queryAudio(
            AssetCenterCategoryEnum cat, Long projectId, Long episodeId, Long userId, int offset, int limit) {
        LambdaQueryWrapper<RightHandAudioRecord> w = Wrappers.lambdaQuery();
        w.select(
                RightHandAudioRecord::getId,
                RightHandAudioRecord::getAudioUrl,
                RightHandAudioRecord::getProjectId,
                RightHandAudioRecord::getEpisodeId,
                RightHandAudioRecord::getCreateTime);
        w.eq(RightHandAudioRecord::getUserId, userId);
        w.eq(RightHandAudioRecord::getStatus, AUDIO_STATUS_SUCCEEDED);
        w.eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(Objects.nonNull(projectId), RightHandAudioRecord::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandAudioRecord::getEpisodeId, episodeId);
        w.orderByDesc(RightHandAudioRecord::getCreateTime).orderByDesc(RightHandAudioRecord::getId);
        w.last(limitOffset(offset, limit));
        List<AssetCenterItemVO> result = new ArrayList<>();
        for (RightHandAudioRecord a : rightHandAudioRecordService.list(w)) {
            result.add(item(
                    cat,
                    a.getId(),
                    "配音#" + a.getId(),
                    a.getAudioUrl(),
                    a.getProjectId(),
                    a.getEpisodeId(),
                    a.getCreateTime()));
        }
        return result;
    }

    private long countEditor(Long projectId, Long episodeId, Long userId) {
        LambdaQueryWrapper<RightHandEpisodeEditor> w = Wrappers.lambdaQuery();
        w.eq(RightHandEpisodeEditor::getUserId, userId);
        w.eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL);
        w.isNotNull(RightHandEpisodeEditor::getFinalVideoUrl);
        w.ne(RightHandEpisodeEditor::getFinalVideoUrl, "");
        w.eq(Objects.nonNull(projectId), RightHandEpisodeEditor::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandEpisodeEditor::getEpisodeId, episodeId);
        return rightHandEpisodeEditorService.count(w);
    }

    private List<AssetCenterItemVO> queryEditor(
            AssetCenterCategoryEnum cat, Long projectId, Long episodeId, Long userId, int offset, int limit) {
        LambdaQueryWrapper<RightHandEpisodeEditor> w = Wrappers.lambdaQuery();
        w.select(
                RightHandEpisodeEditor::getId,
                RightHandEpisodeEditor::getFinalVideoUrl,
                RightHandEpisodeEditor::getProjectId,
                RightHandEpisodeEditor::getEpisodeId,
                RightHandEpisodeEditor::getCreateTime);
        w.eq(RightHandEpisodeEditor::getUserId, userId);
        w.eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL);
        w.isNotNull(RightHandEpisodeEditor::getFinalVideoUrl);
        w.ne(RightHandEpisodeEditor::getFinalVideoUrl, "");
        w.eq(Objects.nonNull(projectId), RightHandEpisodeEditor::getProjectId, projectId);
        w.eq(Objects.nonNull(episodeId), RightHandEpisodeEditor::getEpisodeId, episodeId);
        w.orderByDesc(RightHandEpisodeEditor::getCreateTime).orderByDesc(RightHandEpisodeEditor::getId);
        w.last(limitOffset(offset, limit));
        List<AssetCenterItemVO> result = new ArrayList<>();
        for (RightHandEpisodeEditor e : rightHandEpisodeEditorService.list(w)) {
            result.add(item(
                    cat,
                    e.getId(),
                    "预览视频",
                    e.getFinalVideoUrl(),
                    e.getProjectId(),
                    e.getEpisodeId(),
                    e.getCreateTime()));
        }
        return result;
    }

    private AssetCenterItemVO item(
            AssetCenterCategoryEnum cat,
            Long id,
            String name,
            String mediaUrl,
            Long projectId,
            Long episodeId,
            Date createTime) {
        return AssetCenterItemVO.builder()
                .id(id)
                .categoryCode(cat.getCode())
                .categoryName(cat.getName())
                .name(name)
                .mediaUrl(mediaUrl)
                .projectId(projectId)
                .episodeId(episodeId)
                .createTime(createTime)
                .build();
    }

    @Override
    public AssetCenterDetailVO detail(AssetCenterDetailRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(request.getId()) || StrUtil.isBlank(request.getCategoryCode())) {
            log.error(
                    Messages.get("log.application_core.asset.center.service.impl.asset_center_service_impl.2", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        String code = request.getCategoryCode().trim();
        AssetCenterCategoryEnum cat = AssetCenterCategoryEnum.getByCode(code);
        if (Objects.isNull(cat)) {
            log.error(Messages.get(
                    "log.application_core.asset.center.service.impl.asset_center_service_impl.3", userId, code));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.center.service.impl.asset_center_service_impl.1"));
        }
        Long id = request.getId();
        switch (cat) {
            case SCRIPT:
                return detailScript(cat, id, userId);
            case ROLE:
            case SCENE:
            case PROP:
                return detailRps(cat, id, userId);
            case ROLE_SETTING:
            case SCENE_SETTING:
            case PROP_SETTING:
                return detailForm(cat, id, userId);
            case ROLE_IMAGE:
            case SCENE_IMAGE:
            case PROP_IMAGE:
                return detailFormImage(cat, id, userId);
            case STORYBOARD_SCRIPT:
                return detailStoryboard(cat, id, userId);
            case STORYBOARD_IMAGE:
                return detailGen(cat, GEN_IMAGE_TYPES, false, id, userId);
            case STORYBOARD_VIDEO:
                return detailGen(cat, GEN_VIDEO_TYPES, true, id, userId);
            case DUBBING:
                return detailAudio(cat, id, userId);
            case PREVIEW_VIDEO:
                return detailEditor(cat, id, userId);
            default:
                throw new ServiceException(
                        Messages.get("error.application_core.asset.center.service.impl.asset_center_service_impl.1"));
        }
    }

    private AssetCenterDetailVO detailScript(AssetCenterCategoryEnum cat, Long id, Long userId) {
        RightHandComicScript s = rightHandComicScriptService
                .list(Wrappers.<RightHandComicScript>lambdaQuery()
                        .select(
                                RightHandComicScript::getId, RightHandComicScript::getProjectId,
                                RightHandComicScript::getEpisodeId, RightHandComicScript::getOriginalText,
                                RightHandComicScript::getComicVersion, RightHandComicScript::getStatus,
                                RightHandComicScript::getIsExtracted, RightHandComicScript::getCreateTime)
                        .eq(RightHandComicScript::getId, id)
                        .eq(RightHandComicScript::getUserId, userId)
                        .eq(RightHandComicScript::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        ensureExist(s, cat, id, userId);
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("originalText", s.getOriginalText());
        content.put("comicVersion", s.getComicVersion());
        content.put("status", s.getStatus());
        content.put("isExtracted", s.getIsExtracted());
        String name = Objects.isNull(s.getComicVersion()) ? "剧本" : "剧本 v" + s.getComicVersion();
        return baseDetail(cat, s.getId(), name, s.getProjectId(), s.getEpisodeId(), s.getCreateTime())
                .content(content)
                .build();
    }

    private AssetCenterDetailVO detailRps(AssetCenterCategoryEnum cat, Long id, Long userId) {
        RightHandRolePropScene r = rightHandRolePropSceneService
                .list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .eq(RightHandRolePropScene::getId, id)
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        ensureExist(r, cat, id, userId);
        String expectType = expectedRpsType(cat);
        if (!Objects.equals(expectType, r.getAssetType())) {
            log.error(Messages.get(
                    "log.application_core.asset.center.service.impl.asset_center_service_impl.4",
                    userId,
                    cat.getCode(),
                    r.getAssetType(),
                    id));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("assetType", r.getAssetType());
        content.put("aliasesName", r.getAliasesName());
        content.put("introduction", r.getIntroduction());
        content.put("gender", r.getGender());
        content.put("ageRange", r.getAgeRange());
        content.put("roleLevel", r.getRoleLevel());
        content.put("profileData", r.getProfileData());
        content.put("expectedAppearances", r.getExpectedAppearances());
        content.put("summary", r.getSummary());
        content.put("availableSlots", r.getAvailableSlots());
        content.put("hasCrowd", r.getHasCrowd());
        content.put("crowdDescription", r.getCrowdDescription());
        content.put("firstSceneCode", r.getFirstSceneCode());
        return baseDetail(cat, r.getId(), r.getName(), r.getProjectId(), r.getEpisodeId(), r.getCreateTime())
                .content(content)
                .build();
    }

    private AssetCenterDetailVO detailForm(AssetCenterCategoryEnum cat, Long id, Long userId) {
        RightHandRolePropSceneForm f = rightHandRolePropSceneFormService
                .list(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .eq(RightHandRolePropSceneForm::getId, id)
                        .eq(RightHandRolePropSceneForm::getUserId, userId)
                        .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        ensureExist(f, cat, id, userId);
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("assetId", f.getAssetId());
        content.put("changeReason", f.getChangeReason());
        content.put("promptText", f.getPromptText());
        content.put("visualDescStatus", f.getVisualDescStatus());
        content.put("createSource", f.getCreateSource());
        return baseDetail(cat, f.getId(), f.getName(), f.getProjectId(), f.getEpisodeId(), f.getCreateTime())
                .content(content)
                .build();
    }

    private AssetCenterDetailVO detailFormImage(AssetCenterCategoryEnum cat, Long id, Long userId) {
        RightHandRolePropSceneFormImage img = rightHandRolePropSceneFormImageService
                .list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(
                                RightHandRolePropSceneFormImage::getId, RightHandRolePropSceneFormImage::getFormId,
                                RightHandRolePropSceneFormImage::getAssetId,
                                        RightHandRolePropSceneFormImage::getProjectId,
                                RightHandRolePropSceneFormImage::getEpisodeId, RightHandRolePropSceneFormImage::getName,
                                RightHandRolePropSceneFormImage::getImageUrl,
                                        RightHandRolePropSceneFormImage::getSourceType,
                                RightHandRolePropSceneFormImage::getReferenceImages,
                                        RightHandRolePropSceneFormImage::getIsUse,
                                RightHandRolePropSceneFormImage::getImageStatus,
                                        RightHandRolePropSceneFormImage::getCreateTime)
                        .eq(RightHandRolePropSceneFormImage::getId, id)
                        .eq(RightHandRolePropSceneFormImage::getUserId, userId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        ensureExist(img, cat, id, userId);
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("formId", img.getFormId());
        content.put("assetId", img.getAssetId());
        content.put("sourceType", img.getSourceType());
        content.put("referenceImages", img.getReferenceImages());
        content.put("isUse", img.getIsUse());
        content.put("imageStatus", img.getImageStatus());
        return baseDetail(cat, img.getId(), img.getName(), img.getProjectId(), img.getEpisodeId(), img.getCreateTime())
                .imageUrl(img.getImageUrl())
                .content(content)
                .build();
    }

    private AssetCenterDetailVO detailStoryboard(AssetCenterCategoryEnum cat, Long id, Long userId) {
        RightHandStoryboard s = rightHandStoryboardService
                .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .eq(RightHandStoryboard::getId, id)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        ensureExist(s, cat, id, userId);
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("sortOrder", s.getSortOrder());
        content.put("storyScript", s.getStoryScript());
        content.put("dialogueText", s.getDialogueText());
        content.put("scriptParams", s.getScriptParams());
        content.put("imagePrompt", s.getImagePrompt());
        content.put("videoPrompt", s.getVideoPrompt());
        content.put("videoPromptImage", s.getVideoPromptImage());
        content.put("finalImageId", s.getFinalImageId());
        content.put("finalVideoId", s.getFinalVideoId());
        content.put("finalAudioId", s.getFinalAudioId());
        String name = StrUtil.isNotBlank(s.getTitle())
                ? s.getTitle()
                : ("分镜" + (Objects.isNull(s.getSortOrder()) ? "" : s.getSortOrder()));
        return baseDetail(cat, s.getId(), name, s.getProjectId(), s.getEpisodeId(), s.getCreateTime())
                .content(content)
                .build();
    }

    private AssetCenterDetailVO detailGen(
            AssetCenterCategoryEnum cat, List<String> genTypes, boolean isVideo, Long id, Long userId) {
        RightHandGenRecord g = rightHandGenRecordService
                .list(Wrappers.<RightHandGenRecord>lambdaQuery()
                        .eq(RightHandGenRecord::getId, id)
                        .eq(RightHandGenRecord::getUserId, userId)
                        .in(RightHandGenRecord::getGenType, genTypes)
                        .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        ensureExist(g, cat, id, userId);
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("genType", g.getGenType());
        content.put("storyboardId", g.getStoryboardId());
        content.put("promptText", g.getPromptText());
        content.put("userInputText", g.getUserInputText());
        content.put("genParams", g.getGenParams());
        content.put("modelId", g.getModelId());
        content.put("videoDuration", g.getVideoDuration());
        content.put("costCredits", g.getCostCredits());
        content.put("isSelected", g.getIsSelected());
        content.put("status", g.getStatus());
        String name = (isVideo ? "分镜视频#" : "分镜图#") + g.getId();
        AssetCenterDetailVO.AssetCenterDetailVOBuilder builder = baseDetail(
                        cat, g.getId(), name, g.getProjectId(), g.getEpisodeId(), g.getCreateTime())
                .content(content);
        if (isVideo) {
            builder.videoUrl(g.getFileUrl());
        } else {
            builder.imageUrl(g.getFileUrl());
        }
        return builder.build();
    }

    private AssetCenterDetailVO detailAudio(AssetCenterCategoryEnum cat, Long id, Long userId) {
        RightHandAudioRecord a = rightHandAudioRecordService
                .list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .eq(RightHandAudioRecord::getId, id)
                        .eq(RightHandAudioRecord::getUserId, userId)
                        .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        ensureExist(a, cat, id, userId);
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("storyboardId", a.getStoryboardId());
        content.put("audioSource", a.getAudioSource());
        content.put("ttsText", a.getTtsText());
        content.put("durationMs", a.getDurationMs());
        content.put("enableLipSync", a.getEnableLipSync());
        content.put("status", a.getStatus());
        return baseDetail(cat, a.getId(), "配音#" + a.getId(), a.getProjectId(), a.getEpisodeId(), a.getCreateTime())
                .audioUrl(a.getAudioUrl())
                .videoUrl(a.getSyncVideoUrl())
                .content(content)
                .build();
    }

    private AssetCenterDetailVO detailEditor(AssetCenterCategoryEnum cat, Long id, Long userId) {
        RightHandEpisodeEditor e = rightHandEpisodeEditorService
                .list(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .eq(RightHandEpisodeEditor::getId, id)
                        .eq(RightHandEpisodeEditor::getUserId, userId)
                        .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        ensureExist(e, cat, id, userId);
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("timelineJson", e.getTimelineJson());
        content.put("exportStatus", e.getExportStatus());
        content.put("exportProgress", e.getExportProgress());
        return baseDetail(cat, e.getId(), "预览视频", e.getProjectId(), e.getEpisodeId(), e.getCreateTime())
                .videoUrl(e.getFinalVideoUrl())
                .coverUrl(e.getCoverUrl())
                .content(content)
                .build();
    }

    private String expectedRpsType(AssetCenterCategoryEnum cat) {
        switch (cat) {
            case ROLE:
                return ASSET_TYPE_CHARACTER;
            case SCENE:
                return ASSET_TYPE_SCENE;
            case PROP:
                return ASSET_TYPE_PROP;
            default:
                return null;
        }
    }

    private void ensureExist(Object entity, AssetCenterCategoryEnum cat, Long id, Long userId) {
        if (Objects.isNull(entity)) {
            log.error(Messages.get(
                    "log.application_core.asset.center.service.impl.asset_center_service_impl.5",
                    userId,
                    cat.getCode(),
                    id));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
    }

    private AssetCenterDetailVO.AssetCenterDetailVOBuilder baseDetail(
            AssetCenterCategoryEnum cat, Long id, String name, Long projectId, Long episodeId, Date createTime) {
        return AssetCenterDetailVO.builder()
                .id(id)
                .categoryCode(cat.getCode())
                .categoryName(cat.getName())
                .name(name)
                .projectId(projectId)
                .episodeId(episodeId)
                .createTime(createTime);
    }
}

package cn.tolim.righthand.application.core.asset.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.asset.constants.UserAssetTypeConstants;
import cn.tolim.righthand.application.core.asset.dto.MergedAssetPageRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetCreateRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetDeleteRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetDetailRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetListRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetUpdateRequest;
import cn.tolim.righthand.application.core.asset.service.IUserComicAssetService;
import cn.tolim.righthand.application.core.asset.service.MergedAssetPagePlanner;
import cn.tolim.righthand.application.core.asset.vo.MergedAssetVO;
import cn.tolim.righthand.application.core.asset.vo.UserComicAssetTypeVO;
import cn.tolim.righthand.application.core.asset.vo.UserComicAssetVO;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserComicAsset;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetService;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserComicAssetService;
import cn.tolim.righthand.application.core.platform.util.HiddenStylePromptJsonUtils;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class UserComicAssetServiceImpl implements IUserComicAssetService {

    private static final String DEL_FLAG_NORMAL = "0";
    private static final String STATUS_NORMAL = "0";
    private static final String SOURCE_TYPE_USER = "USER";
    private static final String ASSET_TYPE_STYLE = "style";
    private static final int ASSET_NAME_MAX_LENGTH = 100;

    private static final int IMAGE_URL_MAX_LENGTH = 500;
    private static final int REMARK_MAX_LENGTH = 500;
    private static final int DEFAULT_PAGE_NUM = 1;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private static final Set<String> ALLOWED_ASSET_TYPES = UserAssetTypeConstants.ALLOWED_ASSET_TYPES;

    private static final List<UserComicAssetTypeVO> ALLOWED_TYPE_DICT;

    static {
        List<UserComicAssetTypeVO> list = new ArrayList<>();
        list.add(new UserComicAssetTypeVO("reference_character", "人物参考图", "用户上传的人物参考图，不是真正角色"));
        list.add(new UserComicAssetTypeVO("reference_scene", "场景参考图", "用户上传的场景参考图，不是真正场景"));
        list.add(new UserComicAssetTypeVO("reference_prop", "道具参考图", "用户上传的道具参考图，不是真正道具"));
        list.add(new UserComicAssetTypeVO("style", "风格", "用户自定义风格参考"));
        list.add(new UserComicAssetTypeVO("pose", "姿势", "用户自定义姿势参考"));
        list.add(new UserComicAssetTypeVO("expression", "表情", "用户自定义表情参考"));
        list.add(new UserComicAssetTypeVO("effect", "特效", "用户自定义特效参考"));
        list.add(new UserComicAssetTypeVO("file", "文件", "用户通用参考文件"));
        list.add(new UserComicAssetTypeVO("mood", "情绪神态", "用户自定义情绪或神态参考"));
        list.add(new UserComicAssetTypeVO("camera", "摄影参数", "用户自定义摄影参数"));
        ALLOWED_TYPE_DICT = Collections.unmodifiableList(list);
    }

    @Resource
    private IRightHandUserComicAssetService rightHandUserComicAssetService;

    @Resource
    private IRightHandComicAssetService rightHandComicAssetService;

    @Resource
    private IMediaOssCleanupService mediaOssCleanupService;

    @Resource
    private MediaUrlResolver mediaUrlResolver;

    @Override
    public Long createAsset(UserComicAssetCreateRequest request, Long userId) {
        if (Objects.isNull(request)) {
            log.error(Messages.get("log.application_core.asset.service.impl.user_comic_asset_service_impl.1", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        String assetType = Objects.isNull(request.getAssetType())
                ? null
                : request.getAssetType().trim();
        if (StrUtil.isBlank(assetType) || !ALLOWED_ASSET_TYPES.contains(assetType)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.2", userId, assetType));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_asset_business_service_impl.1"));
        }
        String assetName = Objects.isNull(request.getAssetName())
                ? null
                : request.getAssetName().trim();
        if (StrUtil.isBlank(assetName)) {
            log.error(Messages.get("log.application_core.asset.service.impl.user_comic_asset_service_impl.3", userId));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.1"));
        }
        if (assetName.length() > ASSET_NAME_MAX_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.4",
                    userId,
                    assetName.length()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.2"));
        }
        if (Objects.equals(ASSET_TYPE_STYLE, assetType) && StrUtil.isBlank(request.getPromptText())) {
            log.error(Messages.get("log.application_core.asset.service.impl.user_comic_asset_service_impl.5", userId));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_EMPTY,
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.7"));
        }
        if (StrUtil.isBlank(request.getImageUrl())) {
            log.error(Messages.get("log.application_core.asset.service.impl.user_comic_asset_service_impl.6", userId));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.2"));
        }
        String imageUrl = normalizeImageUrl(request.getImageUrl());
        if (!mediaUrlResolver.isSiteImageUrl(imageUrl)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.7",
                    userId,
                    request.getImageUrl()));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.3"));
        }
        imageUrl = mediaUrlResolver.toRelativePath(imageUrl);
        if (StrUtil.isNotBlank(imageUrl) && imageUrl.length() > IMAGE_URL_MAX_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.8",
                    userId,
                    imageUrl.length()));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.4"));
        }
        if (Objects.nonNull(request.getRemark()) && request.getRemark().length() > REMARK_MAX_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.9",
                    userId,
                    request.getRemark().length()));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.5"));
        }

        RightHandUserComicAsset entity = new RightHandUserComicAsset();
        entity.setUserId(userId);
        entity.setAssetType(assetType);
        entity.setAssetName(assetName);
        entity.setPersonalityDesc(request.getPersonalityDesc());
        entity.setPromptText(request.getPromptText());
        if (Objects.equals(ASSET_TYPE_STYLE, assetType)) {
            entity.setHiddenStylePromptJson(HiddenStylePromptJsonUtils.fromCharacterPrompt(request.getPromptText()));
        }
        entity.setImageUrl(StrUtil.isBlank(imageUrl) ? null : imageUrl);
        entity.setSourceType(SOURCE_TYPE_USER);
        entity.setStatus(STATUS_NORMAL);
        entity.setDelFlag(DEL_FLAG_NORMAL);
        entity.setRemark(request.getRemark());
        Date now = DateUtils.getNowDate();
        entity.setCreateTime(now);
        entity.setCreateBy(String.valueOf(userId));

        boolean ok = rightHandUserComicAssetService.save(entity);
        if (!ok || Objects.isNull(entity.getId())) {
            log.error(Messages.get("log.application_core.asset.service.impl.user_comic_asset_service_impl.10", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6"));
        }
        return entity.getId();
    }

    @Override
    public Map<String, Object> listAsset(UserComicAssetListRequest request, Long userId) {
        if (Objects.isNull(request)) {
            request = new UserComicAssetListRequest();
        }
        String assetType = request.getAssetType();
        if (StrUtil.isNotBlank(assetType) && !ALLOWED_ASSET_TYPES.contains(assetType)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.11", userId, assetType));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_asset_business_service_impl.1"));
        }

        int pageNum = Objects.isNull(request.getPageNum()) || request.getPageNum() <= 0
                ? DEFAULT_PAGE_NUM
                : request.getPageNum();
        int pageSize = Objects.isNull(request.getPageSize()) || request.getPageSize() <= 0
                ? DEFAULT_PAGE_SIZE
                : request.getPageSize();
        if (pageSize > MAX_PAGE_SIZE) {
            pageSize = MAX_PAGE_SIZE;
        }
        Page<RightHandUserComicAsset> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<RightHandUserComicAsset> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandUserComicAsset::getId,
                RightHandUserComicAsset::getAssetType,
                RightHandUserComicAsset::getAssetName,
                RightHandUserComicAsset::getPersonalityDesc,
                RightHandUserComicAsset::getPromptText,
                RightHandUserComicAsset::getImageUrl,
                RightHandUserComicAsset::getSourceType,
                RightHandUserComicAsset::getSortOrder,
                RightHandUserComicAsset::getRemark,
                RightHandUserComicAsset::getCreateTime);
        wrapper.eq(RightHandUserComicAsset::getUserId, userId);
        wrapper.eq(RightHandUserComicAsset::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(RightHandUserComicAsset::getStatus, STATUS_NORMAL);
        if (StrUtil.isNotBlank(assetType)) {
            wrapper.eq(RightHandUserComicAsset::getAssetType, assetType);
        } else {
            wrapper.in(RightHandUserComicAsset::getAssetType, ALLOWED_ASSET_TYPES);
        }
        String keyword = Objects.isNull(request.getKeyword())
                ? null
                : request.getKeyword().trim();
        if (StrUtil.isNotBlank(keyword)) {
            wrapper.like(RightHandUserComicAsset::getAssetName, keyword);
        }
        wrapper.orderByAsc(RightHandUserComicAsset::getSortOrder);
        wrapper.orderByDesc(RightHandUserComicAsset::getCreateTime);

        Page<RightHandUserComicAsset> result = rightHandUserComicAssetService.page(page, wrapper);

        List<UserComicAssetVO> list;
        if (CollectionUtil.isEmpty(result.getRecords())) {
            list = new ArrayList<>();
        } else {
            list = result.getRecords().stream().map(this::toListVO).toList();
        }

        Map<String, Object> data = new HashMap<>();
        data.put("total", result.getTotal());
        data.put("list", list);
        return data;
    }

    @Override
    public Map<String, Object> pageMergedAssets(MergedAssetPageRequest request, Long userId) {
        if (Objects.isNull(request)) {
            request = new MergedAssetPageRequest();
        }
        String assetType = Objects.isNull(request.getAssetType())
                ? null
                : request.getAssetType().trim();
        if (StrUtil.isNotBlank(assetType) && !ALLOWED_ASSET_TYPES.contains(assetType)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.12", userId, assetType));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_asset_business_service_impl.1"));
        }
        String keyword = Objects.isNull(request.getKeyword())
                ? null
                : request.getKeyword().trim();
        String categoryCode = rightHandComicAssetService.normalizeStyleCategoryFilter(request.getCategoryCode());
        if (StrUtil.isNotBlank(categoryCode)
                && StrUtil.isNotBlank(assetType)
                && !Objects.equals(ASSET_TYPE_STYLE, assetType)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.13",
                    userId,
                    assetType,
                    categoryCode));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_asset_business_service_impl.2"));
        }

        int pageNum = Objects.isNull(request.getPageNum()) || request.getPageNum() <= 0
                ? DEFAULT_PAGE_NUM
                : request.getPageNum();
        int pageSize = Objects.isNull(request.getPageSize()) || request.getPageSize() <= 0
                ? DEFAULT_PAGE_SIZE
                : Math.min(request.getPageSize(), MAX_PAGE_SIZE);
        long from = (long) (pageNum - 1) * pageSize;

        long personalCount = Objects.nonNull(userId) && userId > 0 && StrUtil.isBlank(categoryCode)
                ? rightHandUserComicAssetService.count(buildPersonalCountWrapper(userId, assetType, keyword))
                : 0;
        long recommendedCount =
                rightHandComicAssetService.count(buildOfficialCountWrapper(assetType, keyword, categoryCode, true));
        long normalCount =
                rightHandComicAssetService.count(buildOfficialCountWrapper(assetType, keyword, categoryCode, false));
        long total = personalCount + recommendedCount + normalCount;

        List<MergedAssetVO> list = new ArrayList<>();
        for (MergedAssetPagePlanner.Slice slice :
                MergedAssetPagePlanner.plan(from, pageSize, recommendedCount, personalCount, normalCount)) {
            if (Objects.equals(MergedAssetPagePlanner.Segment.CUSTOM, slice.getSegment())) {
                list.addAll(fetchPersonalSlice(userId, assetType, keyword, slice.getOffset(), slice.getLimit()));
            } else {
                boolean recommended =
                        Objects.equals(MergedAssetPagePlanner.Segment.OFFICIAL_RECOMMENDED, slice.getSegment());
                list.addAll(fetchOfficialSlice(
                        assetType, keyword, categoryCode, recommended, slice.getOffset(), slice.getLimit()));
            }
        }

        Map<String, Object> data = new HashMap<>();
        data.put("total", total);
        data.put("pageNum", pageNum);
        data.put("pageSize", pageSize);
        data.put("list", list);
        return data;
    }

    private LambdaQueryWrapper<RightHandUserComicAsset> buildPersonalCountWrapper(
            Long userId, String assetType, String keyword) {
        LambdaQueryWrapper<RightHandUserComicAsset> w = Wrappers.lambdaQuery();
        w.eq(RightHandUserComicAsset::getUserId, userId);
        w.eq(RightHandUserComicAsset::getDelFlag, DEL_FLAG_NORMAL);
        w.eq(RightHandUserComicAsset::getStatus, STATUS_NORMAL);
        if (StrUtil.isNotBlank(assetType)) {
            w.eq(RightHandUserComicAsset::getAssetType, assetType);
        } else {
            w.in(RightHandUserComicAsset::getAssetType, ALLOWED_ASSET_TYPES);
        }
        if (StrUtil.isNotBlank(keyword)) {
            w.like(RightHandUserComicAsset::getAssetName, keyword);
        }
        return w;
    }

    private LambdaQueryWrapper<RightHandComicAsset> buildOfficialCountWrapper(
            String assetType, String keyword, String categoryCode, boolean recommended) {
        LambdaQueryWrapper<RightHandComicAsset> w = Wrappers.lambdaQuery();
        w.eq(RightHandComicAsset::getDelFlag, DEL_FLAG_NORMAL);
        if (StrUtil.isNotBlank(assetType)) {
            w.eq(RightHandComicAsset::getAssetType, assetType);
        } else {
            w.in(RightHandComicAsset::getAssetType, ALLOWED_ASSET_TYPES);
        }
        if (StrUtil.isNotBlank(keyword)) {
            w.like(RightHandComicAsset::getAssetName, keyword);
        }
        w.eq(RightHandComicAsset::getIsRecommended, recommended);
        rightHandComicAssetService.applyStyleCategoryFilter(w, categoryCode);
        return w;
    }

    private List<MergedAssetVO> fetchPersonalSlice(
            Long userId, String assetType, String keyword, long offset, int limit) {
        LambdaQueryWrapper<RightHandUserComicAsset> w = buildPersonalCountWrapper(userId, assetType, keyword);
        w.select(
                RightHandUserComicAsset::getId,
                RightHandUserComicAsset::getAssetType,
                RightHandUserComicAsset::getAssetName,
                RightHandUserComicAsset::getPromptText,
                RightHandUserComicAsset::getImageUrl,
                RightHandUserComicAsset::getSortOrder);
        w.orderByAsc(RightHandUserComicAsset::getSortOrder)
                .orderByDesc(RightHandUserComicAsset::getCreateTime)
                .orderByDesc(RightHandUserComicAsset::getId);
        w.last("LIMIT " + limit + " OFFSET " + offset);
        List<MergedAssetVO> result = new ArrayList<>();
        for (RightHandUserComicAsset a : rightHandUserComicAssetService.list(w)) {
            result.add(MergedAssetVO.builder()
                    .id(a.getId())
                    .sourceFlag("custom")
                    .assetType(a.getAssetType())
                    .assetName(a.getAssetName())
                    .promptText(a.getPromptText())
                    .imageUrl(a.getImageUrl())
                    .categories(Collections.emptyList())
                    .isRecommended(false)
                    .sortOrder(
                            Objects.isNull(a.getSortOrder())
                                    ? null
                                    : a.getSortOrder().longValue())
                    .build());
        }
        return result;
    }

    private List<MergedAssetVO> fetchOfficialSlice(
            String assetType, String keyword, String categoryCode, boolean recommended, long offset, int limit) {
        LambdaQueryWrapper<RightHandComicAsset> w =
                buildOfficialCountWrapper(assetType, keyword, categoryCode, recommended);
        w.select(
                RightHandComicAsset::getId,
                RightHandComicAsset::getAssetType,
                RightHandComicAsset::getAssetName,
                RightHandComicAsset::getPromptText,
                RightHandComicAsset::getImageUrl,
                RightHandComicAsset::getIsRecommended,
                RightHandComicAsset::getSortOrder);
        w.orderByAsc(RightHandComicAsset::getSortOrder).orderByAsc(RightHandComicAsset::getId);
        w.last("LIMIT " + limit + " OFFSET " + offset);
        List<RightHandComicAsset> officialAssets = rightHandComicAssetService.list(w);
        rightHandComicAssetService.attachStyleCategories(officialAssets);
        List<MergedAssetVO> result = new ArrayList<>();
        for (RightHandComicAsset a : officialAssets) {
            result.add(MergedAssetVO.builder()
                    .id(a.getId())
                    .sourceFlag("official")
                    .assetType(a.getAssetType())
                    .assetName(a.getAssetName())
                    .promptText(a.getPromptText())
                    .imageUrl(a.getImageUrl())
                    .categories(a.getCategories())
                    .isRecommended(Boolean.TRUE.equals(a.getIsRecommended()))
                    .sortOrder(
                            Objects.isNull(a.getSortOrder())
                                    ? null
                                    : a.getSortOrder().longValue())
                    .build());
        }
        return result;
    }

    @Override
    public UserComicAssetVO detailAsset(UserComicAssetDetailRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.error(Messages.get("log.application_core.asset.service.impl.user_comic_asset_service_impl.14", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        LambdaQueryWrapper<RightHandUserComicAsset> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandUserComicAsset::getId,
                RightHandUserComicAsset::getUserId,
                RightHandUserComicAsset::getAssetType,
                RightHandUserComicAsset::getAssetName,
                RightHandUserComicAsset::getPersonalityDesc,
                RightHandUserComicAsset::getPromptText,
                RightHandUserComicAsset::getImageUrl,
                RightHandUserComicAsset::getSourceType,
                RightHandUserComicAsset::getSortOrder,
                RightHandUserComicAsset::getStatus,
                RightHandUserComicAsset::getRemark,
                RightHandUserComicAsset::getCreateTime);
        wrapper.eq(RightHandUserComicAsset::getId, request.getId());
        wrapper.eq(RightHandUserComicAsset::getUserId, userId);
        wrapper.eq(RightHandUserComicAsset::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(RightHandUserComicAsset::getStatus, STATUS_NORMAL);
        wrapper.last("LIMIT 1");
        RightHandUserComicAsset entity = rightHandUserComicAssetService.list(wrapper).stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(entity)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.15",
                    userId,
                    request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        UserComicAssetVO vo = new UserComicAssetVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }

    @Override
    public void updateAsset(UserComicAssetUpdateRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.error(Messages.get("log.application_core.asset.service.impl.user_comic_asset_service_impl.16", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }

        LambdaQueryWrapper<RightHandUserComicAsset> queryWrapper = Wrappers.lambdaQuery();
        queryWrapper.select(
                RightHandUserComicAsset::getId,
                RightHandUserComicAsset::getAssetType,
                RightHandUserComicAsset::getHiddenStylePromptJson);
        queryWrapper.eq(RightHandUserComicAsset::getId, request.getId());
        queryWrapper.eq(RightHandUserComicAsset::getUserId, userId);
        queryWrapper.eq(RightHandUserComicAsset::getDelFlag, DEL_FLAG_NORMAL);
        queryWrapper.eq(RightHandUserComicAsset::getStatus, STATUS_NORMAL);
        queryWrapper.last("LIMIT 1");
        RightHandUserComicAsset existed = rightHandUserComicAssetService.list(queryWrapper).stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(existed)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.17",
                    userId,
                    request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (Objects.equals(ASSET_TYPE_STYLE, existed.getAssetType())
                && Objects.nonNull(request.getPromptText())
                && StrUtil.isBlank(request.getPromptText())) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.18",
                    userId,
                    request.getId()));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_EMPTY,
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.7"));
        }

        String trimmedName = null;
        if (Objects.nonNull(request.getAssetName())) {
            trimmedName = request.getAssetName().trim();
            if (StrUtil.isBlank(trimmedName)) {
                log.error(Messages.get(
                        "log.application_core.asset.service.impl.user_comic_asset_service_impl.19",
                        userId,
                        request.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.1"));
            }
            if (trimmedName.length() > ASSET_NAME_MAX_LENGTH) {
                log.error(Messages.get(
                        "log.application_core.asset.service.impl.user_comic_asset_service_impl.20",
                        userId,
                        request.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.2"));
            }
        }
        String normalizedImageUrl = null;
        if (Objects.nonNull(request.getImageUrl()) && StrUtil.isNotBlank(request.getImageUrl())) {
            normalizedImageUrl = normalizeImageUrl(request.getImageUrl());
            if (!mediaUrlResolver.isSiteImageUrl(normalizedImageUrl)) {
                log.error(Messages.get(
                        "log.application_core.asset.service.impl.user_comic_asset_service_impl.21",
                        userId,
                        request.getImageUrl()));
                throw new ServiceException(
                        Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.3"));
            }
            normalizedImageUrl = mediaUrlResolver.toRelativePath(normalizedImageUrl);
            if (normalizedImageUrl.length() > IMAGE_URL_MAX_LENGTH) {
                log.error(Messages.get(
                        "log.application_core.asset.service.impl.user_comic_asset_service_impl.22",
                        userId,
                        normalizedImageUrl.length()));
                throw new ServiceException(
                        Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.4"));
            }
        }
        if (Objects.nonNull(request.getRemark()) && request.getRemark().length() > REMARK_MAX_LENGTH) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.23",
                    userId,
                    request.getRemark().length()));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.5"));
        }

        LambdaUpdateWrapper<RightHandUserComicAsset> update = Wrappers.lambdaUpdate();
        update.eq(RightHandUserComicAsset::getId, request.getId());
        update.eq(RightHandUserComicAsset::getUserId, userId);
        update.eq(RightHandUserComicAsset::getDelFlag, DEL_FLAG_NORMAL);
        update.eq(RightHandUserComicAsset::getStatus, STATUS_NORMAL);
        if (Objects.nonNull(request.getAssetName())) {
            update.set(RightHandUserComicAsset::getAssetName, trimmedName);
        }
        if (Objects.nonNull(request.getPersonalityDesc())) {
            update.set(RightHandUserComicAsset::getPersonalityDesc, request.getPersonalityDesc());
        }
        if (Objects.nonNull(request.getPromptText())) {
            update.set(RightHandUserComicAsset::getPromptText, request.getPromptText());
            if (Objects.equals(ASSET_TYPE_STYLE, existed.getAssetType())) {
                update.set(
                        RightHandUserComicAsset::getHiddenStylePromptJson,
                        HiddenStylePromptJsonUtils.withCharacterPrompt(
                                existed.getHiddenStylePromptJson(), request.getPromptText()));
            }
        }
        if (StrUtil.isNotBlank(normalizedImageUrl)) {
            update.set(RightHandUserComicAsset::getImageUrl, normalizedImageUrl);
        }
        if (Objects.nonNull(request.getRemark())) {
            update.set(RightHandUserComicAsset::getRemark, request.getRemark());
        }
        update.set(RightHandUserComicAsset::getUpdateTime, DateUtils.getNowDate());
        update.set(RightHandUserComicAsset::getUpdateBy, String.valueOf(userId));

        boolean ok = rightHandUserComicAssetService.update(update);
        if (!ok) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.24",
                    userId,
                    request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAsset(UserComicAssetDeleteRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.error(Messages.get("log.application_core.asset.service.impl.user_comic_asset_service_impl.25", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }

        LambdaQueryWrapper<RightHandUserComicAsset> queryWrapper = Wrappers.lambdaQuery();
        queryWrapper.select(RightHandUserComicAsset::getId, RightHandUserComicAsset::getImageUrl);
        queryWrapper.eq(RightHandUserComicAsset::getId, request.getId());
        queryWrapper.eq(RightHandUserComicAsset::getUserId, userId);
        queryWrapper.eq(RightHandUserComicAsset::getDelFlag, DEL_FLAG_NORMAL);
        queryWrapper.eq(RightHandUserComicAsset::getStatus, STATUS_NORMAL);
        queryWrapper.last("LIMIT 1");
        RightHandUserComicAsset existed = rightHandUserComicAssetService.list(queryWrapper).stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(existed)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.26",
                    userId,
                    request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }

        boolean ok = rightHandUserComicAssetService
                        .getBaseMapper()
                        .delete(Wrappers.<RightHandUserComicAsset>lambdaQuery()
                                .eq(RightHandUserComicAsset::getId, request.getId())
                                .eq(RightHandUserComicAsset::getUserId, userId))
                > 0;
        if (!ok) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_comic_asset_service_impl.27",
                    userId,
                    request.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.6"));
        }

        mediaOssCleanupService.cleanupFiles(Collections.singletonList(existed.getImageUrl()));
    }

    @Override
    public List<UserComicAssetTypeVO> listAllowedTypes() {
        return ALLOWED_TYPE_DICT;
    }

    private String normalizeImageUrl(String url) {
        if (Objects.isNull(url)) {
            return null;
        }
        return url.trim();
    }

    private UserComicAssetVO toListVO(RightHandUserComicAsset entity) {
        UserComicAssetVO vo = new UserComicAssetVO();
        vo.setId(entity.getId());
        vo.setAssetType(entity.getAssetType());
        vo.setAssetName(entity.getAssetName());
        vo.setPersonalityDesc(entity.getPersonalityDesc());
        vo.setPromptText(entity.getPromptText());
        vo.setImageUrl(entity.getImageUrl());
        vo.setSourceType(entity.getSourceType());
        vo.setSortOrder(entity.getSortOrder());
        vo.setRemark(entity.getRemark());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }
}

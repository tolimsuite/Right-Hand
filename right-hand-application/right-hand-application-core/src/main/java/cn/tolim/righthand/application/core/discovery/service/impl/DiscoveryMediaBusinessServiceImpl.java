package cn.tolim.righthand.application.core.discovery.service.impl;

import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.ACTION_ADMIN_CREATE;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.ACTION_APPROVE;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.ACTION_DELETE;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.ACTION_REJECT;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.ACTION_RESUBMIT;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.ACTION_REVOKE;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.ACTION_SUBMIT;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.ACTION_UPDATE;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.DEL_DELETED;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.DEL_NORMAL;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.MEDIA_IMAGE;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.MEDIA_VIDEO;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.RATIO_SOURCE_DECLARED;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.REVIEW_APPROVED;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.REVIEW_PENDING;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.REVIEW_REJECTED;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.REVIEW_REVOKED;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.SOURCE_ADMIN;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.SOURCE_USER;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.STATUS_DISABLED;
import static cn.tolim.righthand.application.core.discovery.constant.DiscoveryMediaConstants.STATUS_ENABLED;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoveryPageRequest;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoveryReviewRequest;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoverySaveRequest;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoveryUpdateRequest;
import cn.tolim.righthand.application.core.discovery.dto.DiscoveryPageRequest;
import cn.tolim.righthand.application.core.discovery.dto.UserDiscoveryPageRequest;
import cn.tolim.righthand.application.core.discovery.dto.UserDiscoveryResubmitRequest;
import cn.tolim.righthand.application.core.discovery.dto.UserDiscoverySubmitRequest;
import cn.tolim.righthand.application.core.discovery.service.IDiscoveryMediaBusinessService;
import cn.tolim.righthand.application.core.discovery.util.DiscoveryAspectRatioResolver;
import cn.tolim.righthand.application.core.discovery.util.DiscoveryPagination;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryManageVO;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryPageResult;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryPublicVO;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryReviewLogVO;
import cn.tolim.righthand.application.core.media.service.VerifiedMediaMetadataService;
import cn.tolim.righthand.application.core.platform.domain.RightHandDiscoveryMedia;
import cn.tolim.righthand.application.core.platform.domain.RightHandDiscoveryMediaReviewLog;
import cn.tolim.righthand.application.core.platform.service.IDiscoveryPublisherService;
import cn.tolim.righthand.application.core.platform.service.IRightHandDiscoveryMediaReviewLogService;
import cn.tolim.righthand.application.core.platform.service.IRightHandDiscoveryMediaService;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties.UploadTypeLimit;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.net.URI;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class DiscoveryMediaBusinessServiceImpl implements IDiscoveryMediaBusinessService {
    private static final String ADMIN_PUBLISHER_NAME = "右手 AI精选";
    private static final Set<String> DEFAULT_IMAGE_EXTENSIONS =
            Set.of("jpg", "jpeg", "png", "gif", "bmp", "webp", "avif", "heic", "heif");
    private static final Set<String> DEFAULT_VIDEO_EXTENSIONS =
            Set.of("mp4", "mov", "avi", "mkv", "webm", "m4v", "mpeg", "mpg");

    private final IRightHandDiscoveryMediaService discoveryMediaService;
    private final IRightHandDiscoveryMediaReviewLogService reviewLogService;
    private final IDiscoveryPublisherService discoveryPublisherService;
    private final ISysUserService sysUserService;
    private final MediaUrlResolver mediaUrlResolver;
    private final OssConfigManager ossConfigManager;
    private final VerifiedMediaMetadataService verifiedMediaMetadataService;

    @Override
    public DiscoveryPageResult<DiscoveryPublicVO> pagePublic(DiscoveryPageRequest source) {
        DiscoveryPageRequest request = Objects.requireNonNullElseGet(source, DiscoveryPageRequest::new);
        IPage<RightHandDiscoveryMedia> page = discoveryMediaService.page(
                new Page<>(
                        DiscoveryPagination.pageNum(request.getPageNum()),
                        DiscoveryPagination.pageSize(request.getPageSize(), 24)),
                baseQuery()
                        .eq(RightHandDiscoveryMedia::getReviewStatus, REVIEW_APPROVED)
                        .eq(RightHandDiscoveryMedia::getStatus, STATUS_ENABLED)
                        .like(
                                StrUtil.isNotBlank(request.getName()),
                                RightHandDiscoveryMedia::getName,
                                StrUtil.trim(request.getName()))
                        .eq(
                                StrUtil.isNotBlank(request.getMediaType()),
                                RightHandDiscoveryMedia::getMediaType,
                                request.getMediaType())
                        .orderByAsc(RightHandDiscoveryMedia::getSortOrder)
                        .orderByDesc(RightHandDiscoveryMedia::getPublishTime)
                        .orderByDesc(RightHandDiscoveryMedia::getId));
        Map<Long, SysUser> users = loadUsers(page.getRecords());
        List<DiscoveryPublicVO> data = page.getRecords().stream()
                .map(item -> toPublicVO(item, users.get(item.getUserId())))
                .toList();
        return new DiscoveryPageResult<>(page.getTotal(), data);
    }

    @Override
    public DiscoveryPublicVO getPublic(Long id) {
        RightHandDiscoveryMedia media = discoveryMediaService.getOne(baseQuery()
                .eq(RightHandDiscoveryMedia::getId, id)
                .eq(RightHandDiscoveryMedia::getReviewStatus, REVIEW_APPROVED)
                .eq(RightHandDiscoveryMedia::getStatus, STATUS_ENABLED));
        if (media == null) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.1"));
        }
        SysUser publisher = Objects.equals(media.getSourceType(), SOURCE_USER)
                ? sysUserService.selectUserById(media.getUserId())
                : null;
        return toPublicVO(media, publisher);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submitUser(UserDiscoverySubmitRequest request, Long userId, String username) {
        requireUser(userId);
        NormalizedContent content = normalizeUserContent(request);
        Date now = new Date();
        RightHandDiscoveryMedia media = new RightHandDiscoveryMedia();
        applyContent(media, content);
        media.setUserId(userId);
        media.setSourceType(SOURCE_USER);
        media.setReviewStatus(REVIEW_PENDING);
        media.setSortOrder(0);
        media.setStatus(STATUS_ENABLED);
        media.setDelFlag(DEL_NORMAL);
        media.setCreateBy(operatorName(username, userId));
        media.setCreateTime(now);
        media.setUpdateBy(operatorName(username, userId));
        media.setUpdateTime(now);
        if (!discoveryMediaService.save(media)) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.2"));
        }
        saveLog(
                media.getId(),
                ACTION_SUBMIT,
                null,
                REVIEW_PENDING,
                null,
                SOURCE_USER,
                userId,
                operatorName(username, userId));
        return media.getId();
    }

    @Override
    public DiscoveryPageResult<DiscoveryManageVO> pageUser(UserDiscoveryPageRequest source, Long userId) {
        requireUser(userId);
        UserDiscoveryPageRequest request = Objects.requireNonNullElseGet(source, UserDiscoveryPageRequest::new);
        IPage<RightHandDiscoveryMedia> page = discoveryMediaService.page(
                new Page<>(
                        DiscoveryPagination.pageNum(request.getPageNum()),
                        DiscoveryPagination.pageSize(request.getPageSize(), 20)),
                baseQuery()
                        .eq(RightHandDiscoveryMedia::getUserId, userId)
                        .eq(RightHandDiscoveryMedia::getSourceType, SOURCE_USER)
                        .orderByDesc(RightHandDiscoveryMedia::getCreateTime)
                        .orderByDesc(RightHandDiscoveryMedia::getId));
        SysUser user = sysUserService.selectUserById(userId);
        List<DiscoveryManageVO> data = page.getRecords().stream()
                .map(item -> toManageVO(item, user, false, false))
                .toList();
        return new DiscoveryPageResult<>(page.getTotal(), data);
    }

    @Override
    public DiscoveryManageVO getUser(Long id, Long userId) {
        requireUser(userId);
        RightHandDiscoveryMedia media = getOwned(id, userId);
        return toManageVO(media, sysUserService.selectUserById(userId), false, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resubmitUser(UserDiscoveryResubmitRequest request, Long userId, String username) {
        requireUser(userId);
        RightHandDiscoveryMedia existing = getOwned(request.getId(), userId);
        String before = existing.getReviewStatus();
        if (!Objects.equals(before, REVIEW_REJECTED) && !Objects.equals(before, REVIEW_REVOKED)) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.3"));
        }
        NormalizedContent content = normalizeUserContent(request);
        Date now = new Date();
        RightHandDiscoveryMedia update = new RightHandDiscoveryMedia();
        applyContent(update, content);
        update.setReviewStatus(REVIEW_PENDING);
        update.setReviewReason(null);
        update.setReviewBy(null);
        update.setReviewTime(null);
        update.setPublishTime(null);
        update.setStatus(STATUS_ENABLED);
        update.setUpdateBy(operatorName(username, userId));
        update.setUpdateTime(now);
        int changed = discoveryMediaService.updateByCondition(
                update,
                new LambdaUpdateWrapper<RightHandDiscoveryMedia>()
                        .eq(RightHandDiscoveryMedia::getId, existing.getId())
                        .eq(RightHandDiscoveryMedia::getUserId, userId)
                        .eq(RightHandDiscoveryMedia::getReviewStatus, before)
                        .eq(RightHandDiscoveryMedia::getDelFlag, DEL_NORMAL)
                        .set(RightHandDiscoveryMedia::getCoverUrl, content.coverUrl())
                        .set(RightHandDiscoveryMedia::getMediaUrl, content.mediaUrl())
                        .set(RightHandDiscoveryMedia::getPreviewVideoUrl, content.previewVideoUrl())
                        .set(RightHandDiscoveryMedia::getReviewReason, null)
                        .set(RightHandDiscoveryMedia::getReviewBy, null)
                        .set(RightHandDiscoveryMedia::getReviewTime, null)
                        .set(RightHandDiscoveryMedia::getPublishTime, null));
        ensureChanged(changed, "投稿状态已变化");
        saveLog(
                existing.getId(),
                ACTION_RESUBMIT,
                before,
                REVIEW_PENDING,
                null,
                SOURCE_USER,
                userId,
                operatorName(username, userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long id, Long userId, String username) {
        requireUser(userId);
        RightHandDiscoveryMedia existing = getOwned(id, userId);
        Date now = new Date();
        int changed = discoveryMediaService.updateByCondition(
                null,
                new LambdaUpdateWrapper<RightHandDiscoveryMedia>()
                        .eq(RightHandDiscoveryMedia::getId, id)
                        .eq(RightHandDiscoveryMedia::getUserId, userId)
                        .eq(RightHandDiscoveryMedia::getDelFlag, DEL_NORMAL)
                        .set(RightHandDiscoveryMedia::getStatus, STATUS_DISABLED)
                        .set(RightHandDiscoveryMedia::getDelFlag, DEL_DELETED)
                        .set(RightHandDiscoveryMedia::getUpdateBy, operatorName(username, userId))
                        .set(RightHandDiscoveryMedia::getUpdateTime, now));
        ensureChanged(changed, "投稿已删除");
        saveLog(
                id,
                ACTION_DELETE,
                existing.getReviewStatus(),
                existing.getReviewStatus(),
                "用户删除投稿",
                SOURCE_USER,
                userId,
                operatorName(username, userId));
    }

    @Override
    public DiscoveryPageResult<DiscoveryManageVO> pageAdmin(AdminDiscoveryPageRequest source) {
        AdminDiscoveryPageRequest request = Objects.requireNonNullElseGet(source, AdminDiscoveryPageRequest::new);
        IPage<RightHandDiscoveryMedia> page = discoveryMediaService.page(
                new Page<>(
                        DiscoveryPagination.pageNum(request.getPageNum()),
                        DiscoveryPagination.pageSize(request.getPageSize(), 20)),
                baseQuery()
                        .like(
                                StrUtil.isNotBlank(request.getName()),
                                RightHandDiscoveryMedia::getName,
                                StrUtil.trim(request.getName()))
                        .eq(
                                StrUtil.isNotBlank(request.getMediaType()),
                                RightHandDiscoveryMedia::getMediaType,
                                request.getMediaType())
                        .eq(
                                StrUtil.isNotBlank(request.getSourceType()),
                                RightHandDiscoveryMedia::getSourceType,
                                request.getSourceType())
                        .eq(
                                StrUtil.isNotBlank(request.getReviewStatus()),
                                RightHandDiscoveryMedia::getReviewStatus,
                                request.getReviewStatus())
                        .last("ORDER BY CASE review_status "
                                + "WHEN 'PENDING' THEN 1 WHEN 'APPROVED' THEN 2 "
                                + "WHEN 'REJECTED' THEN 3 WHEN 'REVOKED' THEN 4 ELSE 5 END, "
                                + "create_time DESC, id DESC"));
        Map<Long, SysUser> users = loadUsers(page.getRecords());
        List<DiscoveryManageVO> data = page.getRecords().stream()
                .map(item -> toManageVO(item, users.get(item.getUserId()), false, true))
                .toList();
        return new DiscoveryPageResult<>(page.getTotal(), data);
    }

    @Override
    public DiscoveryManageVO getAdmin(Long id) {
        RightHandDiscoveryMedia media = getExisting(id);
        SysUser user = Objects.equals(media.getSourceType(), SOURCE_USER) && media.getUserId() != null
                ? sysUserService.selectUserById(media.getUserId())
                : null;
        DiscoveryManageVO detail = toManageVO(media, user, true, true);
        detail.setReviewLogs(loadReviewLogs(media.getId()));
        return detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createAdmin(AdminDiscoverySaveRequest request, Long operatorId, String operatorName) {
        NormalizedContent content = normalizeAdminContent(request);
        Date now = new Date();
        RightHandDiscoveryMedia media = new RightHandDiscoveryMedia();
        applyContent(media, content);
        media.setUserId(operatorId);
        media.setSourceType(SOURCE_ADMIN);
        media.setPromptText(trimToNull(request.getPromptText()));
        media.setReviewStatus(REVIEW_APPROVED);
        media.setReviewBy(operatorName(operatorName, operatorId));
        media.setReviewTime(now);
        media.setPublishTime(now);
        media.setSortOrder(normalizeSortOrder(request.getSortOrder()));
        media.setStatus(Objects.requireNonNullElse(request.getStatus(), STATUS_ENABLED));
        media.setDelFlag(DEL_NORMAL);
        media.setCreateBy(operatorName(operatorName, operatorId));
        media.setCreateTime(now);
        media.setUpdateBy(operatorName(operatorName, operatorId));
        media.setUpdateTime(now);
        if (!discoveryMediaService.save(media)) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.4"));
        }
        saveLog(
                media.getId(),
                ACTION_ADMIN_CREATE,
                null,
                REVIEW_APPROVED,
                "后台新增并发布",
                SOURCE_ADMIN,
                operatorId,
                operatorName(operatorName, operatorId));
        return media.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAdmin(AdminDiscoveryUpdateRequest request, Long operatorId, String operatorName) {
        RightHandDiscoveryMedia existing = getExisting(request.getId());
        NormalizedContent content = normalizeAdminContent(request);
        Date now = new Date();
        RightHandDiscoveryMedia update = new RightHandDiscoveryMedia();
        applyContent(update, content);
        update.setPromptText(trimToNull(request.getPromptText()));
        update.setSortOrder(normalizeSortOrder(request.getSortOrder()));
        update.setStatus(Objects.requireNonNullElse(request.getStatus(), STATUS_ENABLED));
        update.setUpdateBy(operatorName(operatorName, operatorId));
        update.setUpdateTime(now);
        int changed = discoveryMediaService.updateByCondition(
                update,
                new LambdaUpdateWrapper<RightHandDiscoveryMedia>()
                        .eq(RightHandDiscoveryMedia::getId, request.getId())
                        .eq(RightHandDiscoveryMedia::getReviewStatus, existing.getReviewStatus())
                        .eq(RightHandDiscoveryMedia::getDelFlag, DEL_NORMAL)
                        .set(RightHandDiscoveryMedia::getMediaUrl, content.mediaUrl())
                        .set(RightHandDiscoveryMedia::getPreviewVideoUrl, content.previewVideoUrl())
                        .set(RightHandDiscoveryMedia::getPromptText, trimToNull(request.getPromptText())));
        ensureChanged(changed, "内容状态已变化");
        saveLog(
                existing.getId(),
                ACTION_UPDATE,
                existing.getReviewStatus(),
                existing.getReviewStatus(),
                "后台修改内容",
                SOURCE_ADMIN,
                operatorId,
                operatorName(operatorName, operatorId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewAdmin(AdminDiscoveryReviewRequest request, Long operatorId, String operatorName) {
        RightHandDiscoveryMedia existing = getExisting(request.getId());
        String action = request.getAction();
        String before;
        String after;
        if (ACTION_APPROVE.equals(action)) {
            boolean restoreAdmin = Objects.equals(existing.getSourceType(), SOURCE_ADMIN)
                    && Objects.equals(existing.getReviewStatus(), REVIEW_REVOKED);
            before = restoreAdmin ? REVIEW_REVOKED : REVIEW_PENDING;
            after = REVIEW_APPROVED;
        } else if (ACTION_REJECT.equals(action)) {
            before = REVIEW_PENDING;
            after = REVIEW_REJECTED;
            requireReason(
                    request.getReason(),
                    Messages.get(
                            "error.application_core.discovery.service.impl.discovery_media_business_service_impl.5"));
        } else if (ACTION_REVOKE.equals(action)) {
            before = REVIEW_APPROVED;
            after = REVIEW_REVOKED;
            requireReason(
                    request.getReason(),
                    Messages.get(
                            "error.application_core.discovery.service.impl.discovery_media_business_service_impl.6"));
        } else {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.7"));
        }
        if (!Objects.equals(existing.getReviewStatus(), before)) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.8"));
        }
        Date now = new Date();
        String reason = trimToNull(request.getReason());
        LambdaUpdateWrapper<RightHandDiscoveryMedia> wrapper = new LambdaUpdateWrapper<RightHandDiscoveryMedia>()
                .eq(RightHandDiscoveryMedia::getId, request.getId())
                .eq(RightHandDiscoveryMedia::getReviewStatus, before)
                .eq(RightHandDiscoveryMedia::getDelFlag, DEL_NORMAL)
                .set(RightHandDiscoveryMedia::getReviewStatus, after)
                .set(RightHandDiscoveryMedia::getReviewReason, reason)
                .set(RightHandDiscoveryMedia::getReviewBy, operatorName(operatorName, operatorId))
                .set(RightHandDiscoveryMedia::getReviewTime, now)
                .set(RightHandDiscoveryMedia::getUpdateBy, operatorName(operatorName, operatorId))
                .set(RightHandDiscoveryMedia::getUpdateTime, now);
        if (ACTION_APPROVE.equals(action)) {
            wrapper.set(RightHandDiscoveryMedia::getPublishTime, now)
                    .set(RightHandDiscoveryMedia::getStatus, STATUS_ENABLED);
        } else if (ACTION_REVOKE.equals(action)) {
            wrapper.set(RightHandDiscoveryMedia::getStatus, STATUS_DISABLED);
        }
        int changed = discoveryMediaService.updateByCondition(null, wrapper);
        ensureChanged(changed, "内容状态已变化");
        saveLog(
                existing.getId(),
                action,
                before,
                after,
                reason,
                SOURCE_ADMIN,
                operatorId,
                operatorName(operatorName, operatorId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAdmin(Long id, Long operatorId, String operatorName) {
        RightHandDiscoveryMedia existing = getExisting(id);
        Date now = new Date();
        int changed = discoveryMediaService.updateByCondition(
                null,
                new LambdaUpdateWrapper<RightHandDiscoveryMedia>()
                        .eq(RightHandDiscoveryMedia::getId, id)
                        .eq(RightHandDiscoveryMedia::getDelFlag, DEL_NORMAL)
                        .set(RightHandDiscoveryMedia::getStatus, STATUS_DISABLED)
                        .set(RightHandDiscoveryMedia::getDelFlag, DEL_DELETED)
                        .set(RightHandDiscoveryMedia::getUpdateBy, operatorName(operatorName, operatorId))
                        .set(RightHandDiscoveryMedia::getUpdateTime, now));
        ensureChanged(changed, "内容已删除");
        saveLog(
                id,
                ACTION_DELETE,
                existing.getReviewStatus(),
                existing.getReviewStatus(),
                "后台删除内容",
                SOURCE_ADMIN,
                operatorId,
                operatorName(operatorName, operatorId));
    }

    private LambdaQueryWrapper<RightHandDiscoveryMedia> baseQuery() {
        return new LambdaQueryWrapper<RightHandDiscoveryMedia>().eq(RightHandDiscoveryMedia::getDelFlag, DEL_NORMAL);
    }

    private RightHandDiscoveryMedia getOwned(Long id, Long userId) {
        RightHandDiscoveryMedia media = discoveryMediaService.getOne(baseQuery()
                .eq(RightHandDiscoveryMedia::getId, id)
                .eq(RightHandDiscoveryMedia::getUserId, userId)
                .eq(RightHandDiscoveryMedia::getSourceType, SOURCE_USER));
        if (media == null) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.9"));
        }
        return media;
    }

    private RightHandDiscoveryMedia getExisting(Long id) {
        RightHandDiscoveryMedia media =
                discoveryMediaService.getOne(baseQuery().eq(RightHandDiscoveryMedia::getId, id));
        if (media == null) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.10"));
        }
        return media;
    }

    private NormalizedContent normalizeUserContent(UserDiscoverySubmitRequest request) {
        if (request == null) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.11"));
        }
        String mediaType = StrUtil.trim(request.getMediaType());
        if (!MEDIA_VIDEO.equals(mediaType) && !MEDIA_IMAGE.equals(mediaType)) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.12"));
        }
        return normalizeContent(
                mediaType,
                request.getName(),
                request.getDescription(),
                request.getCoverUrl(),
                request.getMediaUrl(),
                request.getPreviewVideoUrl(),
                request.getMediaWidth(),
                request.getMediaHeight(),
                true);
    }

    private NormalizedContent normalizeAdminContent(AdminDiscoverySaveRequest request) {
        if (request == null) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.13"));
        }
        return normalizeContent(
                request.getMediaType(),
                request.getName(),
                request.getDescription(),
                request.getCoverUrl(),
                request.getMediaUrl(),
                request.getPreviewVideoUrl(),
                request.getMediaWidth(),
                request.getMediaHeight(),
                false);
    }

    private NormalizedContent normalizeContent(
            String mediaType,
            String name,
            String description,
            String coverUrl,
            String mediaUrl,
            String previewVideoUrl,
            Integer width,
            Integer height,
            boolean allowVideoWithoutCover) {
        String normalizedType = StrUtil.trim(mediaType);
        if (!MEDIA_VIDEO.equals(normalizedType) && !MEDIA_IMAGE.equals(normalizedType)) {
            throw failure(Messages.get("error.application_core.media.service.impl.media_generation_service_impl.36"));
        }
        String normalizedName = requiredText(
                name,
                100,
                Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.1"),
                Messages.get("error.application_core.discovery.service.impl.discovery_media_business_service_impl.14"));
        String normalizedDescription = requiredText(
                description,
                1000,
                Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.57"),
                Messages.get("error.application_core.discovery.service.impl.discovery_media_business_service_impl.15"));
        String normalizedCover =
                allowVideoWithoutCover && MEDIA_VIDEO.equals(normalizedType) && StrUtil.isBlank(coverUrl)
                        ? ""
                        : normalizeMediaUrl(coverUrl, MEDIA_IMAGE, "封面图片不能为空");
        String normalizedMedia = null;
        String normalizedPreview = null;
        if (MEDIA_VIDEO.equals(normalizedType)) {
            normalizedMedia = normalizeMediaUrl(mediaUrl, MEDIA_VIDEO, "视频不能为空");
            if (StrUtil.isNotBlank(previewVideoUrl)) {
                normalizedPreview = normalizeMediaUrl(previewVideoUrl, MEDIA_VIDEO, "预览视频地址不正确");
            }
        } else if (StrUtil.isNotBlank(mediaUrl) || StrUtil.isNotBlank(previewVideoUrl)) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.16"));
        }
        String metadataSource = MEDIA_VIDEO.equals(normalizedType) ? normalizedMedia : normalizedCover;
        VerifiedMediaMetadataService.Metadata metadata =
                verifiedMediaMetadataService.inspect(metadataSource, normalizedType);
        int verifiedWidth = metadata.width();
        int verifiedHeight = metadata.height();
        if (verifiedWidth <= 0 || verifiedHeight <= 0) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.17"));
        }
        if (!Objects.equals(width, verifiedWidth) || !Objects.equals(height, verifiedHeight)) {
            log.info(Messages.get(
                    "log.application_core.discovery.service.impl.discovery_media_business_service_impl.1",
                    normalizedType,
                    width,
                    height,
                    verifiedWidth,
                    verifiedHeight));
        }
        String ratio = DiscoveryAspectRatioResolver.resolve(verifiedWidth, verifiedHeight);
        return new NormalizedContent(
                normalizedType,
                normalizedName,
                normalizedDescription,
                normalizedCover,
                normalizedMedia,
                normalizedPreview,
                verifiedWidth,
                verifiedHeight,
                ratio);
    }

    private String normalizeMediaUrl(String url, String mediaType, String blankMessage) {
        if (StrUtil.isBlank(url)) {
            throw failure(blankMessage);
        }
        String trimmed = StrUtil.trim(url);
        if (trimmed.length() > 500 || !mediaUrlResolver.isSiteMediaUrl(trimmed)) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.18"));
        }
        String extension = extractExtension(trimmed);
        if (!allowedExtensions(mediaType).contains(extension)) {
            throw failure(
                    MEDIA_VIDEO.equals(mediaType)
                            ? Messages.get(
                                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.6")
                            : Messages.get(
                                    "error.application_core.tokendance.provider.image.token_dance_ark_image_strategy.12"));
        }
        return mediaUrlResolver.toRelativePath(trimmed);
    }

    private Set<String> allowedExtensions(String mediaType) {
        OssProperties properties = ossConfigManager.getOssProperties();
        if (properties == null) {
            return Collections.emptySet();
        }
        List<UploadTypeLimit> limits = properties.getUploadTypeLimits();
        if (limits != null && !limits.isEmpty()) {
            Set<String> configured = limits.stream()
                    .filter(Objects::nonNull)
                    .filter(limit -> matchesLimitName(limit.getName(), mediaType))
                    .flatMap(limit ->
                            Objects.requireNonNullElse(limit.getExtensions(), Collections.<String>emptySet()).stream())
                    .map(value -> value.toLowerCase(Locale.ROOT))
                    .collect(Collectors.toSet());
            return configured;
        }
        Set<String> globals = parseExtensions(properties.getAllowedExtensions());
        Set<String> semantic = MEDIA_VIDEO.equals(mediaType) ? DEFAULT_VIDEO_EXTENSIONS : DEFAULT_IMAGE_EXTENSIONS;
        globals.retainAll(semantic);
        return globals;
    }

    private boolean matchesLimitName(String name, String mediaType) {
        String normalized = StrUtil.blankToDefault(name, "").toLowerCase(Locale.ROOT);
        return MEDIA_VIDEO.equals(mediaType)
                ? normalized.contains("视频") || normalized.contains("video")
                : normalized.contains("图片")
                        || normalized.contains("图像")
                        || normalized.contains("image")
                        || normalized.contains("picture");
    }

    private Set<String> parseExtensions(String configured) {
        Set<String> values = new HashSet<>();
        if (StrUtil.isBlank(configured)) {
            return values;
        }
        for (String item : configured.split(",")) {
            String normalized = StrUtil.trim(item).toLowerCase(Locale.ROOT);
            while (normalized.startsWith(".")) {
                normalized = normalized.substring(1);
            }
            if (StrUtil.isNotBlank(normalized)) {
                values.add(normalized);
            }
        }
        return values;
    }

    private String extractExtension(String url) {
        try {
            String path = url.startsWith("http://") || url.startsWith("https://")
                    ? URI.create(url).getPath()
                    : url.split("[?#]", 2)[0];
            int slash = path.lastIndexOf('/');
            int dot = path.lastIndexOf('.');
            return dot > slash && dot < path.length() - 1
                    ? path.substring(dot + 1).toLowerCase(Locale.ROOT)
                    : "";
        } catch (Exception e) {
            return "";
        }
    }

    private void applyContent(RightHandDiscoveryMedia media, NormalizedContent content) {
        media.setMediaType(content.mediaType());
        media.setName(content.name());
        media.setDescription(content.description());
        media.setCoverUrl(content.coverUrl());
        media.setMediaUrl(content.mediaUrl());
        media.setPreviewVideoUrl(content.previewVideoUrl());
        media.setMediaWidth(content.mediaWidth());
        media.setMediaHeight(content.mediaHeight());
        media.setAspectRatio(content.aspectRatio());
        media.setRatioSource(RATIO_SOURCE_DECLARED);
    }

    private Map<Long, SysUser> loadUsers(List<RightHandDiscoveryMedia> mediaList) {
        Set<Long> userIds = mediaList.stream()
                .filter(item -> Objects.equals(item.getSourceType(), SOURCE_USER))
                .map(RightHandDiscoveryMedia::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return discoveryPublisherService.listPublicProfiles(userIds).stream()
                .collect(Collectors.toMap(SysUser::getUserId, user -> user, (left, right) -> left));
    }

    private DiscoveryPublicVO toPublicVO(RightHandDiscoveryMedia source, SysUser user) {
        DiscoveryPublicVO target = new DiscoveryPublicVO();
        target.setId(source.getId());
        target.setName(source.getName());
        target.setDescription(source.getDescription());
        target.setMediaType(source.getMediaType());
        target.setCoverUrl(source.getCoverUrl());
        target.setMediaUrl(source.getMediaUrl());
        target.setPreviewVideoUrl(StrUtil.blankToDefault(source.getPreviewVideoUrl(), source.getMediaUrl()));
        target.setMediaWidth(source.getMediaWidth());
        target.setMediaHeight(source.getMediaHeight());
        target.setAspectRatio(source.getAspectRatio());
        target.setRatioSource(source.getRatioSource());
        target.setSourceType(source.getSourceType());
        if (Objects.equals(source.getSourceType(), SOURCE_ADMIN)) {
            target.setPublisherName(ADMIN_PUBLISHER_NAME);
        } else {
            target.setPublisherName(
                    user == null
                            ? "创作者"
                            : StrUtil.blankToDefault(
                                    user.getNickName(),
                                    Messages.get(
                                            "error.application_core.discovery.service.impl.discovery_media_business_service_impl.19")));
            target.setPublisherAvatar(user == null ? null : user.getAvatar());
        }
        target.setPublishTime(source.getPublishTime());
        return target;
    }

    private DiscoveryManageVO toManageVO(
            RightHandDiscoveryMedia source, SysUser user, boolean includePrompt, boolean includeReviewer) {
        DiscoveryManageVO target = new DiscoveryManageVO();
        target.setId(source.getId());
        target.setUserId(source.getUserId());
        target.setSubmitterName(
                Objects.equals(source.getSourceType(), SOURCE_ADMIN)
                        ? ADMIN_PUBLISHER_NAME
                        : user == null
                                ? "用户" + source.getUserId()
                                : StrUtil.blankToDefault(
                                        user.getNickName(),
                                        Messages.get(
                                                "error.application_core.discovery.service.impl.discovery_media_business_service_impl.20",
                                                source.getUserId())));
        target.setSourceType(source.getSourceType());
        target.setMediaType(source.getMediaType());
        target.setName(source.getName());
        target.setDescription(source.getDescription());
        target.setCoverUrl(source.getCoverUrl());
        target.setMediaUrl(source.getMediaUrl());
        target.setPreviewVideoUrl(source.getPreviewVideoUrl());
        target.setMediaWidth(source.getMediaWidth());
        target.setMediaHeight(source.getMediaHeight());
        target.setAspectRatio(source.getAspectRatio());
        target.setRatioSource(source.getRatioSource());
        target.setReviewStatus(source.getReviewStatus());
        target.setReviewReason(source.getReviewReason());
        if (includeReviewer) {
            target.setReviewBy(source.getReviewBy());
        }
        target.setReviewTime(source.getReviewTime());
        target.setPublishTime(source.getPublishTime());
        target.setSortOrder(source.getSortOrder());
        target.setStatus(source.getStatus());
        target.setCreateTime(source.getCreateTime());
        target.setUpdateTime(source.getUpdateTime());
        if (includePrompt) {
            target.setPromptText(source.getPromptText());
        }
        return target;
    }

    private List<DiscoveryReviewLogVO> loadReviewLogs(Long mediaId) {
        return reviewLogService
                .list(new LambdaQueryWrapper<RightHandDiscoveryMediaReviewLog>()
                        .select(
                                RightHandDiscoveryMediaReviewLog::getAction,
                                RightHandDiscoveryMediaReviewLog::getBeforeStatus,
                                RightHandDiscoveryMediaReviewLog::getAfterStatus,
                                RightHandDiscoveryMediaReviewLog::getReason,
                                RightHandDiscoveryMediaReviewLog::getOperatorType,
                                RightHandDiscoveryMediaReviewLog::getOperatorName,
                                RightHandDiscoveryMediaReviewLog::getCreateTime)
                        .eq(RightHandDiscoveryMediaReviewLog::getMediaId, mediaId)
                        .eq(RightHandDiscoveryMediaReviewLog::getDelFlag, DEL_NORMAL)
                        .orderByDesc(RightHandDiscoveryMediaReviewLog::getCreateTime)
                        .orderByDesc(RightHandDiscoveryMediaReviewLog::getId))
                .stream()
                .map(this::toReviewLogVO)
                .toList();
    }

    private DiscoveryReviewLogVO toReviewLogVO(RightHandDiscoveryMediaReviewLog source) {
        DiscoveryReviewLogVO target = new DiscoveryReviewLogVO();
        target.setAction(source.getAction());
        target.setBeforeStatus(source.getBeforeStatus());
        target.setAfterStatus(source.getAfterStatus());
        target.setReason(source.getReason());
        target.setOperatorType(source.getOperatorType());
        target.setOperatorName(source.getOperatorName());
        target.setCreateTime(source.getCreateTime());
        return target;
    }

    private void saveLog(
            Long mediaId,
            String action,
            String before,
            String after,
            String reason,
            String operatorType,
            Long operatorId,
            String operatorName) {
        RightHandDiscoveryMediaReviewLog log = new RightHandDiscoveryMediaReviewLog();
        log.setMediaId(mediaId);
        log.setAction(action);
        log.setBeforeStatus(before);
        log.setAfterStatus(after);
        log.setReason(reason);
        log.setOperatorType(operatorType);
        log.setOperatorId(operatorId);
        log.setOperatorName(operatorName);
        log.setDelFlag(DEL_NORMAL);
        log.setCreateBy(operatorName);
        log.setCreateTime(new Date());
        if (!reviewLogService.save(log)) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.21"));
        }
    }

    private String requiredText(String value, int maxLength, String blankMessage, String lengthMessage) {
        String normalized = StrUtil.trim(value);
        if (StrUtil.isBlank(normalized)) {
            throw failure(blankMessage);
        }
        if (normalized.length() > maxLength) {
            throw failure(lengthMessage);
        }
        return normalized;
    }

    private String trimToNull(String value) {
        return StrUtil.isBlank(value) ? null : StrUtil.trim(value);
    }

    private void requireReason(String reason, String message) {
        if (StrUtil.isBlank(reason)) {
            throw failure(message);
        }
    }

    private void requireUser(Long userId) {
        if (userId == null || userId <= 0) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.22"));
        }
    }

    private int normalizeSortOrder(Integer value) {
        int normalized = Objects.requireNonNullElse(value, 0);
        if (normalized < 0 || normalized > 999999) {
            throw failure(Messages.get(
                    "error.application_core.discovery.service.impl.discovery_media_business_service_impl.23"));
        }
        return normalized;
    }

    private String operatorName(String name, Long id) {
        return StrUtil.blankToDefault(StrUtil.trim(name), String.valueOf(id));
    }

    private void ensureChanged(int changed, String message) {
        if (changed != 1) {
            throw failure(message);
        }
    }

    private ServiceException failure(String message) {
        log.warn(Messages.get(
                "log.application_core.discovery.service.impl.discovery_media_business_service_impl.2", message));
        return new ServiceException(message);
    }

    private record NormalizedContent(
            String mediaType,
            String name,
            String description,
            String coverUrl,
            String mediaUrl,
            String previewVideoUrl,
            Integer mediaWidth,
            Integer mediaHeight,
            String aspectRatio) {}
}

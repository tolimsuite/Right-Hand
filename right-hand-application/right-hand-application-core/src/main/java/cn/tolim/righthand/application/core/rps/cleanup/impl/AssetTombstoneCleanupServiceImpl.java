package cn.tolim.righthand.application.core.rps.cleanup.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.platform.service.IRightHandScenePlotService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.cleanup.AssetCleanupProperties;
import cn.tolim.righthand.application.core.rps.cleanup.IAssetTombstoneCleanupService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
public class AssetTombstoneCleanupServiceImpl implements IAssetTombstoneCleanupService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String DEL_FLAG_DELETED = "2";
    private static final String DELETE_REASON_AUTO_OVERWRITE = "auto_overwrite";
    private static final String CREATE_SOURCE_AUTO = "auto";
    private static final String ASSET_TYPE_SCENE = "scene";
    private static final String LOCK_KEY = "right-hand:asset-cleanup:lock";
    private static final long LOCK_TTL_HOURS = 6L;

    @Autowired
    private AssetCleanupProperties properties;

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandRolePropSceneService assetService;

    @Autowired
    private IRightHandRolePropSceneFormService formService;

    @Autowired
    private IRightHandRolePropSceneFormImageService formImageService;

    @Autowired
    private IRightHandRoleVoiceBindingService voiceBindingService;

    @Autowired
    private IRightHandScenePlotService scenePlotService;

    @Autowired
    private IRightHandStoryboardService storyboardService;

    @Autowired
    private IMediaOssCleanupService mediaOssCleanupService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Override
    public int cleanExpired() {
        if (!properties.isEnabled()) {
            log.debug(Messages.get("log.application_core.rps.cleanup.impl.asset_tombstone_cleanup_service_impl.1"));
            return 0;
        }
        String lockToken = IdUtil.fastSimpleUUID();
        if (!redisCache.setCacheObjectIfAbsent(LOCK_KEY, lockToken, LOCK_TTL_HOURS, TimeUnit.HOURS)) {
            log.debug(Messages.get("log.application_core.rps.cleanup.impl.asset_tombstone_cleanup_service_impl.2"));
            return 0;
        }
        try {
            return doCleanExpired();
        } finally {
            if (!redisCache.deleteObjectIfValueEquals(LOCK_KEY, lockToken)) {
                log.warn(Messages.get(
                        "log.application_core.rps.cleanup.impl.asset_tombstone_cleanup_service_impl.3", lockToken));
            }
        }
    }

    private int doCleanExpired() {
        Date cutoff = Date.from(Instant.now().minus(properties.getRetentionDays(), ChronoUnit.DAYS));
        List<RightHandRolePropScene> candidates = assetService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .select(
                        RightHandRolePropScene::getId, RightHandRolePropScene::getAssetType,
                        RightHandRolePropScene::getDeletedAt, RightHandRolePropScene::getUpdateTime)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_DELETED)
                .eq(RightHandRolePropScene::getDeleteReason, DELETE_REASON_AUTO_OVERWRITE)
                .isNotNull(RightHandRolePropScene::getDeleteTaskId)
                .lt(RightHandRolePropScene::getDeletedAt, cutoff)
                .lt(RightHandRolePropScene::getUpdateTime, cutoff)
                .orderByAsc(RightHandRolePropScene::getId)
                .last("LIMIT " + properties.getBatchSize()));
        if (CollectionUtil.isEmpty(candidates)) {
            return 0;
        }

        List<CleanupPlan> plans = new ArrayList<>();
        for (RightHandRolePropScene candidate : candidates) {
            try {
                CleanupPlan plan = loadCleanupPlan(candidate.getId(), cutoff);
                if (Objects.nonNull(plan)) {
                    plans.add(plan);
                }
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.cleanup.impl.asset_tombstone_cleanup_service_impl.4",
                                candidate.getId()),
                        e);
            }
        }

        Set<String> allFileUrls = new LinkedHashSet<>();
        plans.forEach(plan -> allFileUrls.addAll(plan.fileUrls()));
        Map<String, Boolean> fileResults = mediaOssCleanupService.cleanupFilesNowByFile(allFileUrls);

        int cleaned = 0;
        for (CleanupPlan plan : plans) {
            try {
                boolean fileFailed =
                        plan.fileUrls().stream().anyMatch(url -> !Boolean.TRUE.equals(fileResults.get(url)));
                if (fileFailed) {
                    continue;
                }
                Boolean removed = transactionTemplate.execute(status -> removeTombstone(plan.assetId(), cutoff));
                if (Boolean.TRUE.equals(removed)) {
                    cleaned++;
                }
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.cleanup.impl.asset_tombstone_cleanup_service_impl.5",
                                plan.assetId()),
                        e);
            }
        }
        log.info(Messages.get(
                "log.application_core.rps.cleanup.impl.asset_tombstone_cleanup_service_impl.6",
                candidates.size(),
                cleaned));
        return cleaned;
    }

    private CleanupPlan loadCleanupPlan(Long assetId, Date cutoff) {
        RightHandRolePropScene root = findEligibleRoot(assetId, cutoff, false);
        if (Objects.isNull(root) || hasProtectedAssociation(root)) {
            return null;
        }
        List<RightHandRolePropSceneFormImage> images =
                formImageService.list(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .select(RightHandRolePropSceneFormImage::getId, RightHandRolePropSceneFormImage::getImageUrl)
                        .eq(RightHandRolePropSceneFormImage::getAssetId, assetId)
                        .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_DELETED));
        Set<String> urls = new LinkedHashSet<>();
        for (RightHandRolePropSceneFormImage image : images) {
            if (StrUtil.isNotBlank(image.getImageUrl())) {
                urls.add(image.getImageUrl().trim());
            }
        }
        return new CleanupPlan(assetId, urls);
    }

    private boolean removeTombstone(Long assetId, Date cutoff) {
        RightHandRolePropScene root = findEligibleRoot(assetId, cutoff, true);
        if (Objects.isNull(root)) {
            return false;
        }
        if (hasProtectedAssociation(root)) {
            log.warn(Messages.get(
                    "log.application_core.rps.cleanup.impl.asset_tombstone_cleanup_service_impl.7", assetId));
            return false;
        }

        formImageService.remove(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                .eq(RightHandRolePropSceneFormImage::getAssetId, assetId)
                .eq(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_DELETED));
        formService.remove(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                .eq(RightHandRolePropSceneForm::getAssetId, assetId)
                .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_DELETED));
        voiceBindingService.remove(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                .eq(RightHandRoleVoiceBinding::getAssetId, assetId)
                .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_DELETED));
        if (Objects.equals(ASSET_TYPE_SCENE, root.getAssetType())) {
            scenePlotService.remove(Wrappers.<RightHandScenePlot>lambdaQuery()
                    .eq(RightHandScenePlot::getSceneId, assetId)
                    .eq(RightHandScenePlot::getDelFlag, DEL_FLAG_DELETED)
                    .eq(RightHandScenePlot::getCreateSource, CREATE_SOURCE_AUTO));
        }

        boolean removed = assetService.remove(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .eq(RightHandRolePropScene::getId, assetId)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_DELETED)
                .eq(RightHandRolePropScene::getDeleteReason, DELETE_REASON_AUTO_OVERWRITE)
                .isNotNull(RightHandRolePropScene::getDeleteTaskId)
                .lt(RightHandRolePropScene::getDeletedAt, cutoff)
                .lt(RightHandRolePropScene::getUpdateTime, cutoff));
        if (!removed) {
            throw new IllegalStateException(
                    Messages.get("error.application_core.rps.cleanup.impl.asset_tombstone_cleanup_service_impl.1"));
        }
        return true;
    }

    private RightHandRolePropScene findEligibleRoot(Long assetId, Date cutoff, boolean forUpdate) {
        var query = Wrappers.<RightHandRolePropScene>lambdaQuery()
                .select(RightHandRolePropScene::getId, RightHandRolePropScene::getAssetType)
                .eq(RightHandRolePropScene::getId, assetId)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_DELETED)
                .eq(RightHandRolePropScene::getDeleteReason, DELETE_REASON_AUTO_OVERWRITE)
                .isNotNull(RightHandRolePropScene::getDeleteTaskId)
                .lt(RightHandRolePropScene::getDeletedAt, cutoff)
                .lt(RightHandRolePropScene::getUpdateTime, cutoff);
        if (forUpdate) {
            query.last("FOR UPDATE");
        }
        return assetService.list(query).stream().findFirst().orElse(null);
    }

    private boolean hasProtectedAssociation(RightHandRolePropScene root) {
        Long assetId = root.getId();
        if (formService.count(Wrappers.<RightHandRolePropSceneForm>lambdaQuery()
                        .eq(RightHandRolePropSceneForm::getAssetId, assetId)
                        .and(wrapper -> wrapper.isNull(RightHandRolePropSceneForm::getDelFlag)
                                .or()
                                .ne(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_DELETED)))
                > 0) {
            return true;
        }
        if (formImageService.count(Wrappers.<RightHandRolePropSceneFormImage>lambdaQuery()
                        .eq(RightHandRolePropSceneFormImage::getAssetId, assetId)
                        .and(wrapper -> wrapper.isNull(RightHandRolePropSceneFormImage::getDelFlag)
                                .or()
                                .ne(RightHandRolePropSceneFormImage::getDelFlag, DEL_FLAG_DELETED)))
                > 0) {
            return true;
        }
        if (voiceBindingService.count(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                        .eq(RightHandRoleVoiceBinding::getAssetId, assetId)
                        .and(wrapper -> wrapper.isNull(RightHandRoleVoiceBinding::getDelFlag)
                                .or()
                                .ne(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_DELETED)))
                > 0) {
            return true;
        }
        if (!Objects.equals(ASSET_TYPE_SCENE, root.getAssetType())) {
            return false;
        }
        if (storyboardService.count(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .eq(RightHandStoryboard::getSourceSceneId, assetId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL))
                > 0) {
            return true;
        }
        return scenePlotService.count(Wrappers.<RightHandScenePlot>lambdaQuery()
                        .eq(RightHandScenePlot::getSceneId, assetId)
                        .and(wrapper -> wrapper.isNull(RightHandScenePlot::getDelFlag)
                                .or()
                                .ne(RightHandScenePlot::getDelFlag, DEL_FLAG_DELETED)
                                .or()
                                .isNull(RightHandScenePlot::getCreateSource)
                                .or()
                                .ne(RightHandScenePlot::getCreateSource, CREATE_SOURCE_AUTO)))
                > 0;
    }

    private record CleanupPlan(Long assetId, Set<String> fileUrls) {}
}

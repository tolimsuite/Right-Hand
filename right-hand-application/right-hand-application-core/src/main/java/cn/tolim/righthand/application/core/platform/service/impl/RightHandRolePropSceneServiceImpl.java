package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.mapper.RightHandRolePropSceneMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IStoryboardSceneSnapshotService;
import cn.tolim.righthand.communal.utils.AssetNameNormalizer;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class RightHandRolePropSceneServiceImpl extends ServiceImpl<RightHandRolePropSceneMapper, RightHandRolePropScene>
        implements IRightHandRolePropSceneService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String DEL_FLAG_DELETED = "2";
    private static final String DELETE_REASON_AUTO_OVERWRITE = "auto_overwrite";
    private static final String ASSET_TYPE_SCENE = "scene";

    @Autowired
    private IStoryboardSceneSnapshotService storyboardSceneSnapshotService;

    @Override
    public String normalizeAssetName(String name) {
        return AssetNameNormalizer.normalize(name);
    }

    @Override
    public void validateActiveNameAvailable(
            Long projectId, Long userId, String assetType, String name, Long excludeId) {
        String normalizedName = validateNameIdentity(projectId, userId, assetType, name);
        LambdaQueryWrapper<RightHandRolePropScene> wrapper = Wrappers.lambdaQuery();
        wrapper.select(RightHandRolePropScene::getId, RightHandRolePropScene::getName);
        wrapper.eq(RightHandRolePropScene::getProjectId, projectId);
        wrapper.eq(RightHandRolePropScene::getUserId, userId);
        wrapper.eq(RightHandRolePropScene::getAssetType, assetType);
        wrapper.eq(RightHandRolePropScene::getDelFlag, "0");
        if (excludeId != null) {
            wrapper.ne(RightHandRolePropScene::getId, excludeId);
        }
        boolean duplicate = this.list(wrapper).stream()
                .anyMatch(asset -> Objects.equals(normalizedName, normalizeAssetName(asset.getName())));
        if (duplicate) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.1",
                    projectId,
                    userId,
                    assetType,
                    excludeId,
                    normalizedName));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.1"));
        }
    }

    @Override
    public boolean save(RightHandRolePropScene entity) {
        if (entity == null) {
            return false;
        }
        String normalizedName = validateNameIdentity(
                entity.getProjectId(), entity.getUserId(), entity.getAssetType(), entity.getName());
        validateActiveNameAvailable(
                entity.getProjectId(), entity.getUserId(), entity.getAssetType(), entity.getName(), null);
        entity.setNameNormalized(normalizedName);
        try {
            return super.save(entity);
        } catch (DuplicateKeyException e) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.2",
                    entity.getProjectId(),
                    entity.getUserId(),
                    entity.getAssetType(),
                    normalizedName));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.1"));
        }
    }

    private String validateNameIdentity(Long projectId, Long userId, String assetType, String name) {
        if (projectId == null) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.3",
                    userId,
                    assetType));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.2"));
        }
        if (userId == null) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.4",
                    projectId,
                    assetType));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.3"));
        }
        if (StrUtil.isBlank(assetType)) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.5",
                    projectId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.4"));
        }
        if (name != null && name.codePointCount(0, name.length()) > AssetNameNormalizer.MAX_DISPLAY_LENGTH) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.6",
                    projectId,
                    userId,
                    assetType));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.2"));
        }
        String normalizedName = normalizeAssetName(name);
        if (StrUtil.isBlank(normalizedName)) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.7",
                    projectId,
                    userId,
                    assetType));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.1"));
        }
        if (normalizedName.codePointCount(0, normalizedName.length()) > AssetNameNormalizer.MAX_NORMALIZED_LENGTH) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.8",
                    projectId,
                    userId,
                    assetType));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.2"));
        }
        return normalizedName;
    }

    @Override
    public RightHandRolePropScene selectRightHandRolePropSceneById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandRolePropScene> selectRightHandRolePropSceneList(
            RightHandRolePropScene rightHandRolePropScene) {
        LambdaQueryWrapper<RightHandRolePropScene> wrapper = Wrappers.lambdaQuery();
        if (rightHandRolePropScene != null) {
            if (rightHandRolePropScene.getProjectId() != null) {
                wrapper.eq(RightHandRolePropScene::getProjectId, rightHandRolePropScene.getProjectId());
            }
            if (rightHandRolePropScene.getEpisodeId() != null) {
                wrapper.eq(RightHandRolePropScene::getEpisodeId, rightHandRolePropScene.getEpisodeId());
            }
            if (rightHandRolePropScene.getUserId() != null) {
                wrapper.eq(RightHandRolePropScene::getUserId, rightHandRolePropScene.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandRolePropScene.getName())) {
                wrapper.like(RightHandRolePropScene::getName, rightHandRolePropScene.getName());
            }
            if (StrUtil.isNotBlank(rightHandRolePropScene.getAssetType())) {
                wrapper.eq(RightHandRolePropScene::getAssetType, rightHandRolePropScene.getAssetType());
            }
            if (StrUtil.isNotBlank(rightHandRolePropScene.getGender())) {
                wrapper.eq(RightHandRolePropScene::getGender, rightHandRolePropScene.getGender());
            }
            if (StrUtil.isNotBlank(rightHandRolePropScene.getAgeRange())) {
                wrapper.eq(RightHandRolePropScene::getAgeRange, rightHandRolePropScene.getAgeRange());
            }
            if (StrUtil.isNotBlank(rightHandRolePropScene.getRoleLevel())) {
                wrapper.eq(RightHandRolePropScene::getRoleLevel, rightHandRolePropScene.getRoleLevel());
            }
            if (StrUtil.isNotBlank(rightHandRolePropScene.getCreateSource())) {
                wrapper.eq(RightHandRolePropScene::getCreateSource, rightHandRolePropScene.getCreateSource());
            }
            if (rightHandRolePropScene.getHasCrowd() != null) {
                wrapper.eq(RightHandRolePropScene::getHasCrowd, rightHandRolePropScene.getHasCrowd());
            }
        }
        wrapper.orderByAsc(RightHandRolePropScene::getFirstSceneCode).orderByDesc(RightHandRolePropScene::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandRolePropScene(RightHandRolePropScene rightHandRolePropScene) {
        rightHandRolePropScene.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandRolePropScene) ? 1 : 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateRightHandRolePropScene(RightHandRolePropScene rightHandRolePropScene) {
        if (rightHandRolePropScene == null || rightHandRolePropScene.getId() == null) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.9"));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.5"));
        }
        LambdaQueryWrapper<RightHandRolePropScene> storedQuery = Wrappers.lambdaQuery();
        storedQuery.eq(RightHandRolePropScene::getId, rightHandRolePropScene.getId());
        storedQuery.last("FOR UPDATE");
        RightHandRolePropScene stored =
                this.list(storedQuery).stream().findFirst().orElse(null);
        if (stored == null) {
            return 0;
        }
        if (Objects.equals(DEL_FLAG_DELETED, stored.getDelFlag())
                && Objects.equals(DELETE_REASON_AUTO_OVERWRITE, stored.getDeleteReason())) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.10",
                    stored.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.2"));
        }
        validateImmutableIdentity(stored, rightHandRolePropScene);
        Long effectiveProjectId = rightHandRolePropScene.getProjectId() == null
                ? stored.getProjectId()
                : rightHandRolePropScene.getProjectId();
        Long effectiveUserId =
                rightHandRolePropScene.getUserId() == null ? stored.getUserId() : rightHandRolePropScene.getUserId();
        String effectiveAssetType = rightHandRolePropScene.getAssetType() == null
                ? stored.getAssetType()
                : rightHandRolePropScene.getAssetType();
        String effectiveName =
                rightHandRolePropScene.getName() == null ? stored.getName() : rightHandRolePropScene.getName();
        validateActiveNameAvailable(
                effectiveProjectId, effectiveUserId, effectiveAssetType, effectiveName, stored.getId());
        if (rightHandRolePropScene.getName() != null) {
            rightHandRolePropScene.setNameNormalized(normalizeAssetName(rightHandRolePropScene.getName()));
        }
        rightHandRolePropScene.setUpdateTime(DateUtils.getNowDate());
        try {
            if (!this.update(
                    rightHandRolePropScene,
                    Wrappers.<RightHandRolePropScene>lambdaUpdate()
                            .eq(RightHandRolePropScene::getId, stored.getId())
                            .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL))) {
                return 0;
            }
        } catch (DuplicateKeyException e) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.11",
                    stored.getId(),
                    effectiveProjectId,
                    effectiveUserId,
                    effectiveAssetType));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.1"));
        }
        if (Objects.equals(ASSET_TYPE_SCENE, stored.getAssetType())
                && rightHandRolePropScene.getName() != null
                && !Objects.equals(stored.getName(), rightHandRolePropScene.getName())) {
            int count = storyboardSceneSnapshotService.synchronizeSceneName(
                    stored.getProjectId(), stored.getUserId(), stored.getName(), rightHandRolePropScene.getName());
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.12",
                    stored.getId(),
                    count));
        }
        return 1;
    }

    private void validateImmutableIdentity(RightHandRolePropScene stored, RightHandRolePropScene update) {
        boolean changed =
                update.getProjectId() != null && !Objects.equals(stored.getProjectId(), update.getProjectId());
        changed = changed
                || update.getEpisodeId() != null && !Objects.equals(stored.getEpisodeId(), update.getEpisodeId());
        changed = changed || update.getUserId() != null && !Objects.equals(stored.getUserId(), update.getUserId());
        changed = changed
                || update.getAssetType() != null && !Objects.equals(stored.getAssetType(), update.getAssetType());
        changed = changed
                || update.getCreateSource() != null
                        && !Objects.equals(stored.getCreateSource(), update.getCreateSource());
        changed = changed || update.getDelFlag() != null && !Objects.equals(stored.getDelFlag(), update.getDelFlag());
        changed = changed
                || update.getDeleteReason() != null
                || update.getDeletedAt() != null
                || update.getDeleteTaskId() != null;
        if (changed) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.13",
                    stored.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.6"));
        }
        if (!Objects.equals(DEL_FLAG_NORMAL, stored.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.14",
                    stored.getId(),
                    stored.getDelFlag()));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.3"));
        }
    }

    @Override
    public int deleteRightHandRolePropSceneByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandRolePropSceneById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}

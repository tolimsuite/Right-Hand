package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.mapper.RightHandRolePropSceneFormMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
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
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class RightHandRolePropSceneFormServiceImpl
        extends ServiceImpl<RightHandRolePropSceneFormMapper, RightHandRolePropSceneForm>
        implements IRightHandRolePropSceneFormService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String DELETE_REASON_AUTO_OVERWRITE = "auto_overwrite";

    @Autowired
    private IRightHandRolePropSceneService assetService;

    @Override
    public RightHandRolePropSceneForm selectRightHandRolePropSceneFormById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandRolePropSceneForm> selectRightHandRolePropSceneFormList(
            RightHandRolePropSceneForm rightHandRolePropSceneForm) {
        LambdaQueryWrapper<RightHandRolePropSceneForm> wrapper = Wrappers.lambdaQuery();
        if (rightHandRolePropSceneForm != null) {
            if (rightHandRolePropSceneForm.getAssetId() != null) {
                wrapper.eq(RightHandRolePropSceneForm::getAssetId, rightHandRolePropSceneForm.getAssetId());
            }
            if (rightHandRolePropSceneForm.getProjectId() != null) {
                wrapper.eq(RightHandRolePropSceneForm::getProjectId, rightHandRolePropSceneForm.getProjectId());
            }
            if (rightHandRolePropSceneForm.getEpisodeId() != null) {
                wrapper.eq(RightHandRolePropSceneForm::getEpisodeId, rightHandRolePropSceneForm.getEpisodeId());
            }
            if (rightHandRolePropSceneForm.getUserId() != null) {
                wrapper.eq(RightHandRolePropSceneForm::getUserId, rightHandRolePropSceneForm.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandRolePropSceneForm.getName())) {
                wrapper.like(RightHandRolePropSceneForm::getName, rightHandRolePropSceneForm.getName());
            }
            if (StrUtil.isNotBlank(rightHandRolePropSceneForm.getVisualDescStatus())) {
                wrapper.eq(
                        RightHandRolePropSceneForm::getVisualDescStatus,
                        rightHandRolePropSceneForm.getVisualDescStatus());
            }
            if (StrUtil.isNotBlank(rightHandRolePropSceneForm.getCreateSource())) {
                wrapper.eq(RightHandRolePropSceneForm::getCreateSource, rightHandRolePropSceneForm.getCreateSource());
            }
        }
        wrapper.orderByDesc(RightHandRolePropSceneForm::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandRolePropSceneForm(RightHandRolePropSceneForm rightHandRolePropSceneForm) {
        requireEditableRoot(rightHandRolePropSceneForm == null ? null : rightHandRolePropSceneForm.getAssetId());
        rightHandRolePropSceneForm.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandRolePropSceneForm) ? 1 : 0;
    }

    @Override
    public int updateRightHandRolePropSceneForm(RightHandRolePropSceneForm rightHandRolePropSceneForm) {
        if (rightHandRolePropSceneForm == null || rightHandRolePropSceneForm.getId() == null) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.1"));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.1"));
        }
        RightHandRolePropSceneForm stored = this.getById(rightHandRolePropSceneForm.getId());
        if (stored == null) {
            return 0;
        }
        requireEditableRoot(stored.getAssetId());
        validateImmutableIdentity(stored, rightHandRolePropSceneForm);
        rightHandRolePropSceneForm.setUpdateTime(DateUtils.getNowDate());
        return this.update(
                        rightHandRolePropSceneForm,
                        Wrappers.<RightHandRolePropSceneForm>lambdaUpdate()
                                .eq(RightHandRolePropSceneForm::getId, stored.getId())
                                .eq(RightHandRolePropSceneForm::getDelFlag, DEL_FLAG_NORMAL))
                ? 1
                : 0;
    }

    private RightHandRolePropScene requireEditableRoot(Long assetId) {
        RightHandRolePropScene root = assetId == null ? null : assetService.getById(assetId);
        if (root == null || !Objects.equals(DEL_FLAG_NORMAL, root.getDelFlag())) {
            if (root != null && Objects.equals(DELETE_REASON_AUTO_OVERWRITE, root.getDeleteReason())) {
                log.info(Messages.get(
                        "log.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.2",
                        assetId));
                throw new ServiceException(Messages.get(
                        "error.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.2"));
            }
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.3",
                    assetId));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.3"));
        }
        return root;
    }

    private void validateImmutableIdentity(RightHandRolePropSceneForm stored, RightHandRolePropSceneForm update) {
        boolean changed = update.getAssetId() != null && !Objects.equals(stored.getAssetId(), update.getAssetId());
        changed = changed
                || update.getProjectId() != null && !Objects.equals(stored.getProjectId(), update.getProjectId());
        changed = changed
                || update.getEpisodeId() != null && !Objects.equals(stored.getEpisodeId(), update.getEpisodeId());
        changed = changed || update.getUserId() != null && !Objects.equals(stored.getUserId(), update.getUserId());
        changed = changed
                || update.getCreateSource() != null
                        && !Objects.equals(stored.getCreateSource(), update.getCreateSource());
        changed = changed || update.getDelFlag() != null && !Objects.equals(stored.getDelFlag(), update.getDelFlag());
        if (changed) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.4",
                    stored.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.4"));
        }
        if (!Objects.equals(DEL_FLAG_NORMAL, stored.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.5",
                    stored.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_form_service_impl.5"));
        }
    }

    @Override
    public int deleteRightHandRolePropSceneFormByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandRolePropSceneFormById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}

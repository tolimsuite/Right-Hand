package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublicProjectVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishItemVo;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicProjectMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.util.HiddenStylePromptJsonUtils;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class RightHandComicProjectServiceImpl extends ServiceImpl<RightHandComicProjectMapper, RightHandComicProject>
        implements IRightHandComicProjectService {
    @Autowired
    private RightHandComicProjectMapper rightHandComicProjectMapper;

    @Override
    public RightHandComicProject selectRightHandComicProjectById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandComicProject> selectRightHandComicProjectList(RightHandComicProject rightHandComicProject) {
        LambdaQueryWrapper<RightHandComicProject> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandComicProject::getId,
                RightHandComicProject::getUserId,
                RightHandComicProject::getProjectName,
                RightHandComicProject::getProjectDesc,
                RightHandComicProject::getPendingProjectName,
                RightHandComicProject::getPendingProjectDesc,
                RightHandComicProject::getProjectType,
                RightHandComicProject::getCoverUrl,
                RightHandComicProject::getPendingCoverUrl,
                RightHandComicProject::getAspectRatio,
                RightHandComicProject::getScriptType,
                RightHandComicProject::getVideoStyleType,
                RightHandComicProject::getVideoStyleValue,
                RightHandComicProject::getDefaultGenMode,
                RightHandComicProject::getDefaultCreationMode,
                RightHandComicProject::getCurrentStep,
                RightHandComicProject::getStatus,
                RightHandComicProject::getStatusReason,
                RightHandComicProject::getIsPublic,
                RightHandComicProject::getPublishTime,
                RightHandComicProject::getDelFlag,
                RightHandComicProject::getCreateTime,
                RightHandComicProject::getCreateBy,
                RightHandComicProject::getUpdateTime,
                RightHandComicProject::getUpdateBy,
                RightHandComicProject::getRemark);
        if (rightHandComicProject != null) {
            if (rightHandComicProject.getUserId() != null) {
                wrapper.eq(RightHandComicProject::getUserId, rightHandComicProject.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandComicProject.getProjectName())) {
                wrapper.like(RightHandComicProject::getProjectName, rightHandComicProject.getProjectName());
            }
            if (StrUtil.isNotBlank(rightHandComicProject.getProjectType())) {
                wrapper.eq(RightHandComicProject::getProjectType, rightHandComicProject.getProjectType());
            }
            if (StrUtil.isNotBlank(rightHandComicProject.getAspectRatio())) {
                wrapper.eq(RightHandComicProject::getAspectRatio, rightHandComicProject.getAspectRatio());
            }
            if (StrUtil.isNotBlank(rightHandComicProject.getScriptType())) {
                wrapper.eq(RightHandComicProject::getScriptType, rightHandComicProject.getScriptType());
            }
            if (StrUtil.isNotBlank(rightHandComicProject.getVideoStyleType())) {
                wrapper.eq(RightHandComicProject::getVideoStyleType, rightHandComicProject.getVideoStyleType());
            }
            if (StrUtil.isNotBlank(rightHandComicProject.getDefaultGenMode())) {
                wrapper.eq(RightHandComicProject::getDefaultGenMode, rightHandComicProject.getDefaultGenMode());
            }
            if (StrUtil.isNotBlank(rightHandComicProject.getDefaultCreationMode())) {
                wrapper.eq(
                        RightHandComicProject::getDefaultCreationMode, rightHandComicProject.getDefaultCreationMode());
            }
            if (rightHandComicProject.getCurrentStep() != null) {
                wrapper.eq(RightHandComicProject::getCurrentStep, rightHandComicProject.getCurrentStep());
            }
            if (rightHandComicProject.getStatus() != null) {
                wrapper.eq(RightHandComicProject::getStatus, rightHandComicProject.getStatus());
            }
            if (StrUtil.isNotBlank(rightHandComicProject.getIsPublic())) {
                wrapper.eq(RightHandComicProject::getIsPublic, rightHandComicProject.getIsPublic());
            }
        }
        wrapper.orderByDesc(RightHandComicProject::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandComicProject(RightHandComicProject rightHandComicProject) {
        rightHandComicProject.setHiddenStylePromptJson(normalizeHiddenStylePrompt(
                rightHandComicProject.getHiddenStylePromptJson(), rightHandComicProject.getId()));
        rightHandComicProject.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandComicProject) ? 1 : 0;
    }

    @Override
    public int updateRightHandComicProject(RightHandComicProject rightHandComicProject) {
        rightHandComicProject.setVideoStyleType(null);
        rightHandComicProject.setVideoStyleValue(null);
        rightHandComicProject.setHiddenStylePromptJson(null);
        rightHandComicProject.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandComicProject) ? 1 : 0;
    }

    @Override
    public int deleteRightHandComicProjectByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandComicProjectById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }

    private String normalizeHiddenStylePrompt(String json, Long id) {
        try {
            return HiddenStylePromptJsonUtils.normalize(json);
        } catch (IllegalArgumentException e) {
            log.error(
                    Messages.get(
                            "log.application_core.platform.service.impl.right_hand_comic_project_service_impl.1", id),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_comic_asset_service_impl.6"));
        }
    }

    @Override
    public List<RightHandPublishItemVo> selectPublishItemVoList(
            String publishState, String projectName, String projectType, String keyword) {
        return rightHandComicProjectMapper.selectPublishItemVoList(publishState, projectName, projectType, keyword);
    }

    @Override
    public List<RightHandPublicProjectVo> selectPublicProjectVoList(String projectName, String projectType) {
        return rightHandComicProjectMapper.selectPublicProjectVoList(projectName, projectType);
    }
}

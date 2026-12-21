package cn.tolim.righthand.application.core.publish.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.enums.AuditActionEnum;
import cn.tolim.righthand.application.core.enums.AuditTargetTypeEnum;
import cn.tolim.righthand.application.core.enums.ProjectStatusEnum;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandPublishWhitelist;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishItemVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishUserVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishWhitelistVo;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAuditRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandPublishWhitelistService;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserProfileService;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishActionRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishListRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishPermissionRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishUserSearchRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminWhitelistAddRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminWhitelistQueryRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminWhitelistRemoveRequest;
import cn.tolim.righthand.application.core.publish.service.IAdminPublishBusinessService;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AdminPublishBusinessServiceImpl implements IAdminPublishBusinessService {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String IS_PUBLIC_YES = "1";

    private static final String IS_PUBLIC_NO = "0";

    private static final Integer USER_PUBLISH_ENABLED = 1;

    private static final Integer USER_PUBLISH_DISABLED = 0;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandComicAuditRecordService rightHandComicAuditRecordService;

    @Autowired
    private IRightHandPublishWhitelistService rightHandPublishWhitelistService;

    @Autowired
    private IRightHandUserProfileService rightHandUserProfileService;

    @Autowired
    private ISysUserService sysUserService;

    @Override
    public List<RightHandPublishItemVo> selectPublishList(AdminPublishListRequest request) {
        return rightHandComicProjectService.selectPublishItemVoList(
                request.getPublishState(), request.getProjectName(), request.getProjectType(), request.getKeyword());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void forceOnline(AdminPublishActionRequest request, String operator) {
        RightHandComicProject project = loadProject(request.getId());
        if (!Objects.equals(project.getStatus(), ProjectStatusEnum.AUDIT_PASSED.getValue())) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.1",
                    request.getId(),
                    project.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.14"));
        }
        if (Objects.equals(IS_PUBLIC_YES, project.getIsPublic())) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.2",
                    request.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.admin_publish_business_service_impl.1"));
        }
        LambdaUpdateWrapper<RightHandComicProject> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicProject::getId, request.getId());
        updateWrapper.set(RightHandComicProject::getIsPublic, IS_PUBLIC_YES);
        updateWrapper.set(RightHandComicProject::getPublishTime, DateUtils.getNowDate());
        updateWrapper.set(RightHandComicProject::getStatusReason, request.getReason());
        updateWrapper.set(RightHandComicProject::getUpdateBy, operator);
        updateWrapper.set(RightHandComicProject::getUpdateTime, DateUtils.getNowDate());
        rightHandComicProjectService.update(updateWrapper);
        rightHandComicAuditRecordService.saveAuditRecord(
                AuditTargetTypeEnum.PROJECT.getValue(),
                request.getId(),
                project.getUserId(),
                AuditActionEnum.FORCE_ONLINE.getValue(),
                project.getStatus(),
                project.getStatus(),
                request.getReason(),
                operator);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void forceOffline(AdminPublishActionRequest request, String operator) {
        if (StrUtil.isBlank(request.getReason())) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.3",
                    request.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.1"));
        }
        RightHandComicProject project = loadProject(request.getId());
        if (!Objects.equals(IS_PUBLIC_YES, project.getIsPublic())) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.4",
                    request.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.admin_publish_business_service_impl.2"));
        }
        LambdaUpdateWrapper<RightHandComicProject> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicProject::getId, request.getId());
        updateWrapper.set(RightHandComicProject::getIsPublic, IS_PUBLIC_NO);
        updateWrapper.set(RightHandComicProject::getStatusReason, request.getReason());
        updateWrapper.set(RightHandComicProject::getUpdateBy, operator);
        updateWrapper.set(RightHandComicProject::getUpdateTime, DateUtils.getNowDate());
        rightHandComicProjectService.update(updateWrapper);
        rightHandComicAuditRecordService.saveAuditRecord(
                AuditTargetTypeEnum.PROJECT.getValue(),
                request.getId(),
                project.getUserId(),
                AuditActionEnum.FORCE_OFFLINE.getValue(),
                project.getStatus(),
                project.getStatus(),
                request.getReason(),
                operator);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revokeAudit(AdminPublishActionRequest request, String operator) {
        if (StrUtil.isBlank(request.getReason())) {
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.1"));
        }
        RightHandComicProject project = loadProject(request.getId());
        if (!Objects.equals(project.getStatus(), ProjectStatusEnum.AUDIT_PASSED.getValue())) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.5",
                    request.getId(),
                    project.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.admin_publish_business_service_impl.3"));
        }
        Integer beforeStatus = project.getStatus();
        Integer afterStatus = ProjectStatusEnum.AUDIT_FAILED.getValue();
        LambdaUpdateWrapper<RightHandComicProject> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandComicProject::getId, request.getId());
        updateWrapper.eq(RightHandComicProject::getStatus, beforeStatus);
        updateWrapper.set(RightHandComicProject::getStatus, afterStatus);
        updateWrapper.set(RightHandComicProject::getIsPublic, IS_PUBLIC_NO);
        updateWrapper.set(RightHandComicProject::getStatusReason, request.getReason());
        updateWrapper.set(RightHandComicProject::getUpdateBy, operator);
        updateWrapper.set(RightHandComicProject::getUpdateTime, DateUtils.getNowDate());
        boolean updated = rightHandComicProjectService.update(updateWrapper);
        if (!updated) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.6",
                    request.getId(),
                    beforeStatus));
            throw new ServiceException(
                    Messages.get("error.application_core.audit.service.impl.admin_audit_business_service_impl.3"));
        }
        rightHandComicAuditRecordService.saveAuditRecord(
                AuditTargetTypeEnum.PROJECT.getValue(),
                request.getId(),
                project.getUserId(),
                AuditActionEnum.REVOKE.getValue(),
                beforeStatus,
                afterStatus,
                request.getReason(),
                operator);
    }

    @Override
    public List<RightHandPublishWhitelistVo> selectWhitelist(AdminWhitelistQueryRequest request) {
        return rightHandPublishWhitelistService.selectWhitelistVoList(request.getKeyword());
    }

    @Override
    public void addWhitelist(AdminWhitelistAddRequest request, String operator) {
        SysUser user = sysUserService.selectUserById(request.getUserId());
        if (Objects.isNull(user)) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.7",
                    request.getUserId()));
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.admin_publish_business_service_impl.6"));
        }
        if (rightHandPublishWhitelistService.existsByUserId(request.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.8",
                    request.getUserId()));
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.admin_publish_business_service_impl.4"));
        }
        RightHandPublishWhitelist entity = new RightHandPublishWhitelist();
        entity.setUserId(request.getUserId());
        entity.setRemark(request.getRemark());
        entity.setCreateBy(operator);
        entity.setCreateTime(DateUtils.getNowDate());
        rightHandPublishWhitelistService.save(entity);
    }

    @Override
    public void removeWhitelist(AdminWhitelistRemoveRequest request, String operator) {
        RightHandPublishWhitelist entity = rightHandPublishWhitelistService.getById(request.getId());
        if (Objects.isNull(entity)) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.9",
                    request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.episode_final_video_download_service_impl.3"));
        }
        rightHandPublishWhitelistService.removeById(request.getId());
        log.info(Messages.get(
                "log.application_core.publish.service.impl.admin_publish_business_service_impl.10",
                request.getId(),
                entity.getUserId(),
                operator));
    }

    @Override
    public List<RightHandPublishUserVo> searchUsers(AdminPublishUserSearchRequest request) {
        List<RightHandPublishUserVo> users = rightHandPublishWhitelistService.searchPublishUsers(
                request.getKeyword().trim());
        for (RightHandPublishUserVo user : users) {
            String nickName = StrUtil.isBlank(user.getNickName()) ? "" : user.getNickName();
            user.setNickName(nickName + "(" + user.getUserId() + ")");
        }
        return users;
    }

    @Override
    public void setUserPublishPermission(AdminPublishPermissionRequest request, String operator) {
        if (!Objects.equals(USER_PUBLISH_ENABLED, request.getPublishEnabled())
                && !Objects.equals(USER_PUBLISH_DISABLED, request.getPublishEnabled())) {
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.admin_publish_business_service_impl.5"));
        }
        RightHandUserProfile profile = rightHandUserProfileService.getByUserId(request.getUserId());
        if (Objects.isNull(profile)) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.11",
                    request.getUserId()));
            throw new ServiceException(
                    Messages.get("error.application_core.publish.service.impl.admin_publish_business_service_impl.6"));
        }
        LambdaUpdateWrapper<RightHandUserProfile> updateWrapper = Wrappers.lambdaUpdate();
        updateWrapper.eq(RightHandUserProfile::getId, profile.getId());
        updateWrapper.set(RightHandUserProfile::getPublishEnabled, request.getPublishEnabled());
        updateWrapper.set(RightHandUserProfile::getUpdateBy, operator);
        updateWrapper.set(RightHandUserProfile::getUpdateTime, DateUtils.getNowDate());
        rightHandUserProfileService.update(updateWrapper);
        log.info(Messages.get(
                "log.application_core.publish.service.impl.admin_publish_business_service_impl.12",
                request.getUserId(),
                request.getPublishEnabled(),
                operator));
    }

    private RightHandComicProject loadProject(Long projectId) {
        RightHandComicProject project =
                rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                        .eq(RightHandComicProject::getId, projectId)
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL));
        if (Objects.isNull(project)) {
            log.info(Messages.get(
                    "log.application_core.publish.service.impl.admin_publish_business_service_impl.13", projectId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        return project;
    }
}

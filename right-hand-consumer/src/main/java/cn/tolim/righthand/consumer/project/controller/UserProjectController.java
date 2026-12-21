package cn.tolim.righthand.consumer.project.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.project.dto.UserProjectCreateRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectDeleteRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectDetailRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectPublishRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectQueryRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectSubmitAuditRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectUnpublishRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectUpdateRequest;
import cn.tolim.righthand.application.core.project.service.IUserProjectBusinessService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/project")
public class UserProjectController extends BaseController {
    @Resource
    private IUserProjectBusinessService userProjectBusinessService;

    @PostMapping("/list")
    public AjaxResult list(@RequestBody UserProjectQueryRequest request) {
        Long userId = SecurityUtils.getUserId();
        List<RightHandComicProject> list = userProjectBusinessService.selectUserProjectList(request, userId);
        long total = new PageInfo<>(list).getTotal();
        AjaxResult result = AjaxResult.success();
        result.put("total", total);
        result.put("data", userProjectBusinessService.convertToVOList(list));
        return result;
    }

    @PostMapping("/detail")
    public AjaxResult getInfo(@Valid @RequestBody UserProjectDetailRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandComicProject project = userProjectBusinessService.selectUserProjectById(request.getId(), userId);
        if (project == null) {
            return error(Messages.get("message.consumer.project.controller.user_project_controller.1"));
        }
        return success(userProjectBusinessService.convertToVO(project));
    }

    @PostMapping("/create")
    public AjaxResult add(@Valid @RequestBody UserProjectCreateRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandComicProject project = userProjectBusinessService.insertUserProject(request, userId);
        return success(userProjectBusinessService.convertToVO(project));
    }

    @PostMapping("/update")
    public AjaxResult edit(@Valid @RequestBody UserProjectUpdateRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            RightHandComicProject project = userProjectBusinessService.updateUserProject(request, userId);
            return success(userProjectBusinessService.convertToVO(project));
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }

    @PostMapping("/delete")
    public AjaxResult remove(@Valid @RequestBody UserProjectDeleteRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            int result = userProjectBusinessService.softDeleteUserProjectById(request.getId(), userId);
            return toAjax(result);
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }

    @PostMapping("/submit-audit")
    public AjaxResult submitAudit(@Valid @RequestBody UserProjectSubmitAuditRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            userProjectBusinessService.submitAudit(request.getId(), userId);
            return success(Messages.get("message.consumer.episode.user_episode_controller.1"));
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }

    @PostMapping("/publish")
    public AjaxResult publish(@Valid @RequestBody UserProjectPublishRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            RightHandComicProject project = userProjectBusinessService.publishProject(request, userId);
            return success(userProjectBusinessService.convertToVO(project));
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }

    @PostMapping("/unpublish")
    public AjaxResult unpublish(@Valid @RequestBody UserProjectUnpublishRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            RightHandComicProject project = userProjectBusinessService.unpublishProject(request.getId(), userId);
            return success(userProjectBusinessService.convertToVO(project));
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }
}

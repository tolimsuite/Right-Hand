package cn.tolim.righthand.consumer.projectgenconfig;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.projectgenconfig.dto.ProjectGenConfigQueryRequest;
import cn.tolim.righthand.application.core.projectgenconfig.dto.SaveProjectGenConfigRequest;
import cn.tolim.righthand.application.core.projectgenconfig.service.IProjectGenConfigService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/project/gen-config")
public class ProjectGenConfigController extends BaseController {
    @Resource
    private IProjectGenConfigService projectGenConfigService;

    @PostMapping("/save")
    public AjaxResult save(@Valid @RequestBody SaveProjectGenConfigRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            return AjaxResult.success(
                    Messages.get("message.consumer.projectgenconfig.project_gen_config_controller.1"),
                    projectGenConfigService.saveConfig(request, userId));
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }

    @PostMapping("/get")
    public AjaxResult get(@Valid @RequestBody ProjectGenConfigQueryRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            return AjaxResult.success(
                    projectGenConfigService.listConfig(request.getProjectId(), request.getEpisodeId(), userId));
        } catch (RuntimeException e) {
            logger.error(e.getMessage());
            return error(e.getMessage());
        }
    }
}

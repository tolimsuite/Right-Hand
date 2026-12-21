package cn.tolim.righthand.consumer.step;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.step.dto.StepAdvanceRequest;
import cn.tolim.righthand.application.core.step.dto.StepStatusRequest;
import cn.tolim.righthand.application.core.step.service.ICreationStepService;
import cn.tolim.righthand.application.core.step.vo.StepStatusVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/step")
public class CreationStepController extends BaseController {

    @Resource
    private ICreationStepService creationStepService;

    @PostMapping("/status")
    public AjaxResult status(@Valid @RequestBody StepStatusRequest request) {
        Long userId = SecurityUtils.getUserId();
        StepStatusVO vo = creationStepService.getStepStatus(request.getProjectId(), request.getEpisodeId(), userId);
        return success(vo);
    }

    @PostMapping("/advance")
    public AjaxResult advance(@Valid @RequestBody StepAdvanceRequest request) {
        Long userId = SecurityUtils.getUserId();
        creationStepService.tryAdvanceStep(
                request.getProjectId(), request.getEpisodeId(), userId, request.getCompletedStep());
        return success();
    }
}

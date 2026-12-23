package cn.tolim.righthand.consumer.canvas.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.canvas.dto.CanvasAudioOperationRequest;
import cn.tolim.righthand.application.core.canvas.service.CanvasAudioOperationService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/studio/audio")
public class StudioAudioController extends BaseController {
    @Resource
    private CanvasAudioOperationService audioOperationService;

    @Operation(
            summary = "Run a canvas audio edit operation",
            description =
                    "Deterministically trims, changes speed or splits an authorized canvas audio resource and returns registered audio outputs. No model task is created.")
    @PostMapping("/operation")
    public AjaxResult operation(@RequestBody CanvasAudioOperationRequest request) {
        return success(audioOperationService.operate(request, SecurityUtils.getUserId()));
    }
}

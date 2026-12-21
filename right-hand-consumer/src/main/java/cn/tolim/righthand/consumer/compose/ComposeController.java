package cn.tolim.righthand.consumer.compose;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.compose.dto.ComposeAcceptResult;
import cn.tolim.righthand.application.core.compose.dto.ComposeStatusRequest;
import cn.tolim.righthand.application.core.compose.dto.ComposeStatusResult;
import cn.tolim.righthand.application.core.compose.dto.StoryboardComposeRequest;
import cn.tolim.righthand.application.core.compose.service.VideoComposeService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/compose")
public class ComposeController extends BaseController {

    @Resource
    private VideoComposeService videoComposeService;

    @PostMapping("/voiceover")
    public AjaxResult voiceover(@RequestBody StoryboardComposeRequest request) {
        ComposeAcceptResult result = videoComposeService.composeWithVoiceover(request);
        return success(result);
    }

    @PostMapping("/status")
    public AjaxResult status(@Valid @RequestBody ComposeStatusRequest request) {
        ComposeStatusResult result = videoComposeService.queryComposeStatus(request);
        return success(result);
    }

    @Operation(summary = "Stops one-click dubbing")
    @PostMapping("/cancel")
    public AjaxResult cancel(@Valid @RequestBody ComposeStatusRequest request) {
        videoComposeService.cancelVoiceover(request);
        return success();
    }
}

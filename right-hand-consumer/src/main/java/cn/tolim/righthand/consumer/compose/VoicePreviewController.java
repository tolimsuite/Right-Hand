package cn.tolim.righthand.consumer.compose;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.compose.dto.VoicePreviewRequest;
import cn.tolim.righthand.application.core.compose.dto.VoicePreviewResult;
import cn.tolim.righthand.application.core.compose.service.VoicePreviewService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/voice/preview")
public class VoicePreviewController extends BaseController {

    @Resource
    private VoicePreviewService voicePreviewService;

    @PostMapping
    public AjaxResult preview(@RequestBody VoicePreviewRequest request) {
        VoicePreviewResult result = voicePreviewService.preview(request);
        return success(result);
    }
}

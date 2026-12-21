package cn.tolim.righthand.consumer.media.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.media.dto.MinimaxMusicGenerateRequest;
import cn.tolim.righthand.application.core.media.service.impl.MinimaxMusicGenerationService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/music")
@RequiredArgsConstructor
public class MinimaxMusicController extends BaseController {

    private final MinimaxMusicGenerationService musicGenerationService;

    @PostMapping("/generate")
    public AjaxResult generate(@RequestBody MinimaxMusicGenerateRequest request) {
        return success(musicGenerationService.generate(request, SecurityUtils.getUserId()));
    }
}

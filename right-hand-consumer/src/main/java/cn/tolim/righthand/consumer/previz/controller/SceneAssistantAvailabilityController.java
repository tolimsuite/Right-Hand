package cn.tolim.righthand.consumer.previz.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.compute.SceneAssistantSettings;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/previz")
public class SceneAssistantAvailabilityController {
    private final SceneAssistantSettings settings;

    public SceneAssistantAvailabilityController(SceneAssistantSettings settings) {
        this.settings = settings;
    }

    @PostMapping("/scene-assistant/availability")
    public AjaxResult availability() {
        return AjaxResult.success(Map.of("available", settings.available()));
    }
}

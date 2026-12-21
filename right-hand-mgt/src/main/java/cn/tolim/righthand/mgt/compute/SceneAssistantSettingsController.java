package cn.tolim.righthand.mgt.compute;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.compute.SceneAssistantSettings;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/compute/scene-assistant")
public class SceneAssistantSettingsController extends BaseController {
    private final SceneAssistantSettings settings;

    public SceneAssistantSettingsController(SceneAssistantSettings settings) {
        this.settings = settings;
    }

    public record Update(
            @NotNull(message = "{validation.mgt.compute.scene_assistant_settings_controller.1}")
            Boolean enabled) {}

    @GetMapping
    @PreAuthorize("@ss.hasPermi('right-hand:compute:query')")
    public AjaxResult read() {
        return success(settings.read());
    }

    @PutMapping
    @PreAuthorize("@ss.hasPermi('right-hand:compute:edit')")
    @Log(title = "场景助手开关", businessType = BusinessType.UPDATE)
    public AjaxResult update(@Valid @RequestBody Update request) {
        return success(settings.update(request.enabled(), getUsername()));
    }
}

package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.model.requestlog.ModelRequestLogStore;
import cn.tolim.righthand.application.core.model.requestlog.ModelRequestLogStore.Settings;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import java.io.IOException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/model-request-log")
public class ModelRequestLogController {
    private final ModelRequestLogStore logs;

    public ModelRequestLogController(ModelRequestLogStore logs) {
        this.logs = logs;
    }

    @PreAuthorize("@ss.hasPermi('system:model-request-log:list')")
    @GetMapping
    public AjaxResult list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String provider,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Long before,
            @RequestParam(defaultValue = "30") int size) {
        return AjaxResult.success(logs.list(type, provider, model, before, size));
    }

    @PreAuthorize("@ss.hasPermi('system:model-request-log:detail')")
    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable long id) {
        try {
            return AjaxResult.success((Object) logs.detail(id));
        } catch (IOException unavailable) {
            return AjaxResult.error(Messages.get("message.mgt.platform.controller.model_request_log_controller.1"));
        }
    }

    @PreAuthorize("@ss.hasPermi('system:model-request-log:manage')")
    @GetMapping("/settings")
    public AjaxResult settings() {
        return AjaxResult.success(logs.status());
    }

    @PreAuthorize("@ss.hasPermi('system:model-request-log:manage')")
    @PutMapping("/settings")
    public AjaxResult save(@RequestBody Settings settings) {
        try {
            return AjaxResult.success(logs.save(settings));
        } catch (IllegalArgumentException invalid) {
            return AjaxResult.error(Messages.get("message.mgt.platform.controller.model_request_log_controller.2"));
        } catch (IOException unavailable) {
            return AjaxResult.error(Messages.get("message.mgt.platform.controller.model_request_log_controller.3"));
        }
    }
}

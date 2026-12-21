package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.media.service.MediaProviderRouteHealth;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.mgt.platform.monitor.ModelQueueMonitorService;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/modelmonitor")
@RequiredArgsConstructor
public class ModelQueueMonitorController extends BaseController {
    private final ModelQueueMonitorService modelQueueMonitorService;
    private final MediaProviderRouteHealth routeHealth;

    @PreAuthorize("@ss.hasPermi('right-hand:modelmonitor:list')")
    @GetMapping("/snapshot")
    public AjaxResult snapshot() {
        return success(modelQueueMonitorService.getSnapshot());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:modelmonitor:list')")
    @GetMapping("/route-health")
    public AjaxResult routeHealth(@RequestParam String modelCode) {
        if (modelCode.isBlank() || modelCode.length() > 160)
            return error(Messages.get("message.mgt.platform.controller.model_queue_monitor_controller.1"));
        return success(routeHealth.monitor(modelCode));
    }
}

package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.voice.dto.VoiceWorkbenchPublishRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceWorkbenchRequest;
import cn.tolim.righthand.application.core.voice.service.VoiceWorkbenchService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(API_PATH + "/voice-workbench")
@RequiredArgsConstructor
public class VoiceWorkbenchController {
    private final VoiceWorkbenchService workbench;

    @GetMapping("/capabilities")
    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:query')")
    @Operation(summary = "Queries model voice creation capabilities and limits")
    public AjaxResult capabilities(@RequestParam Long modelId) {
        return AjaxResult.success(workbench.capabilities(modelId));
    }

    @PostMapping("/quote")
    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:add')")
    @Operation(summary = "Quotes and issues a quote reference bound to the administrator and model configuration")
    public AjaxResult quote(@Valid @RequestBody VoiceWorkbenchRequest request) {
        return AjaxResult.success(workbench.quote(request, SecurityUtils.getUserId()));
    }

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:add')")
    @Operation(summary = "Creates a unified voice task after confirming upstream costs")
    public AjaxResult create(@Valid @RequestBody VoiceWorkbenchRequest request) {
        return AjaxResult.success(workbench.create(request, SecurityUtils.getUserId()));
    }

    @PostMapping("/samples")
    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:add')")
    @Operation(summary = "Validates and uploads an authorized clone sample")
    public AjaxResult samples(
            @RequestParam Long modelId, @RequestParam boolean rightsConfirmed, @RequestParam MultipartFile file) {
        return AjaxResult.success(workbench.upload(modelId, file, rightsConfirmed, SecurityUtils.getUserId()));
    }

    @GetMapping("/tasks/{taskId}")
    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:query')")
    @Operation(
            summary =
                    "Read-only query of the caller's backend voice tasks; does not trigger upstream polling or rebuilding")
    public AjaxResult task(@PathVariable Long taskId) {
        return AjaxResult.success(workbench.task(taskId, SecurityUtils.getUserId()));
    }

    @PostMapping("/publish")
    @PreAuthorize("@ss.hasPermi('right-hand:voice-library:add') and @ss.hasPermi('right-hand:voice-library:edit')")
    @Operation(summary = "Saves the persisted creation result as a draft or publishes it to the voice library")
    public AjaxResult publish(@Valid @RequestBody VoiceWorkbenchPublishRequest request) {
        return AjaxResult.success(workbench.publish(request, SecurityUtils.getUserId()));
    }
}

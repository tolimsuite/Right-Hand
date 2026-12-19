package cn.tolim.righthand.mgt.platform.controller;

import cn.tolim.righthand.application.core.model.definition.OfficialImageCapabilityTemplateRegistry;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/right-hand/right-hand-model")
public class OfficialImageCapabilityTemplateController extends BaseController {
    private final OfficialImageCapabilityTemplateRegistry templates;

    @GetMapping("/image-capability-template/{modelId}")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:edit')")
    @Operation(summary = "预览官方图片能力补齐", description = "保留已有参数、协议与价格；新增能力默认停用，仅预览不保存。")
    public AjaxResult preview(@PathVariable Long modelId) {
        return success(templates.preview(modelId));
    }
}

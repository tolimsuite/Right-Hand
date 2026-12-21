package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.orchestration.IAiOrchestrationService;
import cn.tolim.righthand.application.core.orchestration.dto.RetireResourceRequest;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/orchestration")
public class RightHandAiOrchestrationController extends BaseController {
    @Autowired
    private IAiOrchestrationService orchestrationService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:remove')")
    @GetMapping("/models/{id}/impact")
    public AjaxResult previewModel(@PathVariable("id") Long id) {
        return success(orchestrationService.previewModelRetirement(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-model:remove')")
    @Log(title = "AI业务编排-模型受控下线", businessType = BusinessType.DELETE)
    @PostMapping("/models/{id}/retire")
    public AjaxResult retireModel(@PathVariable("id") Long id, @Valid @RequestBody RetireResourceRequest request) {
        orchestrationService.retireModel(id, request, SecurityUtils.getUsername());
        return success(Messages.get("message.mgt.platform.controller.right_hand_ai_orchestration_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:agent:remove')")
    @GetMapping("/agents/{id}/impact")
    public AjaxResult previewAgent(@PathVariable("id") Long id) {
        return success(orchestrationService.previewAgentRetirement(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:agent:remove')")
    @Log(title = "AI业务编排-智能体受控下线", businessType = BusinessType.DELETE)
    @PostMapping("/agents/{id}/retire")
    public AjaxResult retireAgent(@PathVariable("id") Long id, @Valid @RequestBody RetireResourceRequest request) {
        orchestrationService.retireAgent(id, request, SecurityUtils.getUsername());
        return success(Messages.get("message.mgt.platform.controller.right_hand_ai_orchestration_controller.2"));
    }
}

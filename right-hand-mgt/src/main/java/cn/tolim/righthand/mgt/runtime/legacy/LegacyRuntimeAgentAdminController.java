package cn.tolim.righthand.mgt.runtime.legacy;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.runtime.dto.GenericRuntimeRequests;
import cn.tolim.righthand.application.core.runtime.legacy.dto.LegacyRuntimeAgentRequests;
import cn.tolim.righthand.application.core.runtime.legacy.service.LegacyRuntimeAgentAdminService;
import cn.tolim.righthand.application.core.runtime.service.GenericRuntimeService;
import cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/runtime-plan-agent")
public class LegacyRuntimeAgentAdminController {
    private final LegacyRuntimeAgentAdminService service;
    private final RuntimeToolRegistry tools;
    private final GenericRuntimeService runtime;

    @ModelAttribute
    public void requireLegacyFamily(
            @RequestHeader(value = LegacyRuntimeAgentRequests.ADMIN_FAMILY_HEADER, required = false) String family) {
        if (!LegacyRuntimeAgentRequests.LEGACY_PLAN.equals(family))
            throw new ServiceException(
                    Messages.get("error.mgt.runtime.controller.runtime_agent_admin_controller.1"), 409);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:edit')")
    @PostMapping("/draft/try-run")
    public AjaxResult tryDraft(@Valid @RequestBody GenericRuntimeRequests.DraftTryRun request) {
        return AjaxResult.success(
                runtime.tryDraft(request, "AGENT", SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:query')")
    @PostMapping("/model/options")
    public AjaxResult modelOptions() {
        return AjaxResult.success(service.modelOptions());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:query')")
    @PostMapping("/skill/options")
    public AjaxResult skillOptions() {
        return AjaxResult.success(service.skillOptions(SecurityUtils.getUserId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:query')")
    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody(required = false) LegacyRuntimeAgentRequests.Page request) {
        return page(service.page(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:query')")
    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody LegacyRuntimeAgentRequests.Id request) {
        return AjaxResult.success(service.detail(request.getId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:edit')")
    @PostMapping("/create")
    public AjaxResult create(@Valid @RequestBody LegacyRuntimeAgentRequests.Create request) {
        return AjaxResult.success(
                service.create(request, SecurityUtils.getUserId(), SecurityUtils.getUsername(), true));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:edit')")
    @PostMapping("/identity/edit")
    public AjaxResult edit(@Valid @RequestBody LegacyRuntimeAgentRequests.Identity request) {
        service.editIdentity(request, SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:edit')")
    @PostMapping("/status")
    public AjaxResult status(@Valid @RequestBody LegacyRuntimeAgentRequests.Status request) {
        service.status(request, SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:remove')")
    @PostMapping("/remove")
    public AjaxResult remove(@Valid @RequestBody LegacyRuntimeAgentRequests.Id request) {
        service.remove(request.getId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:query')")
    @PostMapping("/version/list")
    public AjaxResult versions(@Valid @RequestBody LegacyRuntimeAgentRequests.VersionPage request) {
        return page(service.versions(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:query')")
    @PostMapping("/version/detail")
    public AjaxResult version(@Valid @RequestBody LegacyRuntimeAgentRequests.Id request) {
        return AjaxResult.success(service.version(request.getId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:query')")
    @PostMapping("/draft/detail")
    public AjaxResult draft(@Valid @RequestBody LegacyRuntimeAgentRequests.DraftDetail request) {
        return AjaxResult.success(
                service.draft(request.getAgentId(), request.getBaseVersionId(), SecurityUtils.getUserId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:edit')")
    @PostMapping("/draft/save")
    public AjaxResult saveDraft(@Valid @RequestBody LegacyRuntimeAgentRequests.DraftSave request) {
        return AjaxResult.success(service.saveDraft(
                request,
                request.getDraftId(),
                request.getDraftDigest(),
                SecurityUtils.getUserId(),
                SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:edit')")
    @PostMapping("/draft/validate")
    public AjaxResult validate(@Valid @RequestBody LegacyRuntimeAgentRequests.DraftPayload request) {
        return AjaxResult.success(service.validate(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:edit')")
    @PostMapping("/draft/publish")
    public AjaxResult publish(@Valid @RequestBody LegacyRuntimeAgentRequests.Publish request) {
        return AjaxResult.success(service.publish(request, SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:edit')")
    @PostMapping("/version/activate")
    public AjaxResult activate(@Valid @RequestBody LegacyRuntimeAgentRequests.Activate request) {
        service.activate(request, SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:query')")
    @PostMapping("/tool/options")
    public AjaxResult toolOptions() {
        return AjaxResult.success(tools.options());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:run:list')")
    @PostMapping("/run/list")
    public AjaxResult runs(@Valid @RequestBody(required = false) LegacyRuntimeAgentRequests.RunPage request) {
        return page(service.runs(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:runtimeAgent:run:query')")
    @PostMapping("/run/detail")
    public AjaxResult run(@Valid @RequestBody LegacyRuntimeAgentRequests.Id request) {
        return AjaxResult.success(runtime.adminRun(request.getId(), "AGENT"));
    }

    private static AjaxResult page(Page<?> source) {
        AjaxResult result = AjaxResult.success();
        result.put("total", source.getTotal());
        result.put("data", source.getRecords());
        return result;
    }
}

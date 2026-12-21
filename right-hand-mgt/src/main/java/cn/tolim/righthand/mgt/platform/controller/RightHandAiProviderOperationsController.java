package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.dto.ProviderUpstreamTaskQuery;
import cn.tolim.righthand.application.core.platform.service.IProviderUpstreamOperationsService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/provider/{providerId}/operations")
@RequiredArgsConstructor
@Tag(
        name = "Provider upstream operations",
        description = "Queries balance and upstream tasks according to provider capabilities")
public class RightHandAiProviderOperationsController extends BaseController {

    private final IProviderUpstreamOperationsService operationsService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:query')")
    @GetMapping("/capabilities")
    @Operation(
            summary = "Queries upstream operations capabilities",
            description = "Returns the balance and task query capabilities declared by the current provider")
    public AjaxResult capabilities(@PathVariable Long providerId) {
        return success(operationsService.capabilities(providerId));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:query')")
    @GetMapping("/balance")
    @Operation(
            summary = "Queries upstream balance",
            description = "Queries provider resource package balances within a time range")
    public AjaxResult balance(
            @PathVariable Long providerId,
            @RequestParam(required = false) Long startTime,
            @RequestParam(required = false) Long endTime,
            @RequestParam(required = false) String resourcePackName) {
        return success(operationsService.balance(providerId, startTime, endTime, resourcePackName));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:list')")
    @PostMapping("/tasks")
    @Operation(
            summary = "Query upstream tasks",
            description = "Queries provider tasks filtered by exact task number or cursor")
    public AjaxResult tasks(
            @PathVariable Long providerId, @RequestBody(required = false) ProviderUpstreamTaskQuery query) {
        return success(operationsService.tasks(providerId, query));
    }
}

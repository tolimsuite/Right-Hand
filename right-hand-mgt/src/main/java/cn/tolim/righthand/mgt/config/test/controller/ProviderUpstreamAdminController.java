package cn.tolim.righthand.mgt.config.test.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.service.ProviderUpstreamDiscoveryService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.mgt.config.test.ProviderUpstreamVerificationService;
import cn.tolim.righthand.support.result.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/provider")
@RequiredArgsConstructor
public class ProviderUpstreamAdminController extends BaseController {
    private final ProviderUpstreamDiscoveryService discoveryService;
    private final ProviderUpstreamVerificationService verificationService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:query')")
    @GetMapping("/{providerId}/upstream-models")
    public AjaxResult upstreamModels(@PathVariable Long providerId) {
        return success(discoveryService.discover(providerId));
    }

    @PreAuthorize("@ss.hasPermi('system:config:test')")
    @PostMapping("/{providerId}/verify-models")
    public AjaxResult verifyModels(@PathVariable Long providerId) {
        return success(verificationService.verify(providerId));
    }
}

package cn.tolim.righthand.mgt.config.test.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.mgt.config.test.ProviderConnectivityAdminService;
import cn.tolim.righthand.support.result.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/provider")
@RequiredArgsConstructor
public class ProviderConnectivityTestController extends BaseController {
    private final ProviderConnectivityAdminService connectivityService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:query')")
    @PostMapping("/{providerId}/connectivity-test")
    public AjaxResult test(@PathVariable Long providerId) {
        ConfigTestResult result = connectivityService.test(providerId);
        return success(result);
    }
}

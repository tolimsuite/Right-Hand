package cn.tolim.righthand.mgt.config.test.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.communal.config.test.ConfigConnectivityTestRegistry;
import cn.tolim.righthand.communal.config.test.ConfigTestRequest;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.mgt.config.test.TestPayloadSecretResolver;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/system/config")
@RequiredArgsConstructor
public class ConfigConnectivityTestController extends BaseController {

    private final ConfigConnectivityTestRegistry registry;

    private final TestPayloadSecretResolver secretResolver;

    @PreAuthorize("@ss.hasPermi('system:config:test')")
    @PostMapping("/test")
    public AjaxResult test(@RequestBody @Valid ConfigTestRequest request) {
        secretResolver.restoreMaskedSecrets(request.getTestKey(), request.getPayload());
        ConfigTestResult result = registry.run(request);
        if (!SecurityUtils.isAdmin(SecurityUtils.getUserId())) {
            result.setDetails(null);
        }
        return AjaxResult.success(result);
    }
}

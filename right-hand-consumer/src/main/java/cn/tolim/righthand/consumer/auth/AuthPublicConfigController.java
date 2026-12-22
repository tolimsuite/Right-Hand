package cn.tolim.righthand.consumer.auth;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.auth.service.PublicConfigService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/auth")
public class AuthPublicConfigController {
    @Resource
    private PublicConfigService publicConfigService;

    @Anonymous
    @CryptoIgnore
    @Operation(summary = "Gets anonymous public site configuration")
    @RequestMapping(
            value = "/public-config",
            method = {RequestMethod.GET, RequestMethod.POST})
    public AjaxResult publicConfig() {
        return AjaxResult.success(publicConfigService.publicConfig());
    }
}

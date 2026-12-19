package cn.tolim.righthand.consumer.auth;

import cn.tolim.righthand.application.core.auth.service.ApiCryptoService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Tag(name = "接口加密", description = "RSA 公钥下发")
@RestController
@RequestMapping("/auth/crypto")
public class ApiCryptoController {

    @Resource
    private ApiCryptoService apiCryptoService;

    @Operation(summary = "获取加密公钥", description = "下发 RSA 公钥，前端用于加密一次性 AES 密钥")
    @Anonymous
    @CryptoIgnore
    @PostMapping("/public-key")
    public AjaxResult publicKey() {
        return AjaxResult.success(apiCryptoService.getPublicKey());
    }
}

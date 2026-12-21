package cn.tolim.righthand.consumer.auth;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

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
@Tag(name = "API encryption", description = "RSA public key distribution")
@RestController
@RequestMapping(API_PATH + "/auth/crypto")
public class ApiCryptoController {

    @Resource
    private ApiCryptoService apiCryptoService;

    @Operation(
            summary = "Gets the encryption public key",
            description = "Returns the RSA public key for the frontend to encrypt a one-time AES key")
    @Anonymous
    @CryptoIgnore
    @PostMapping("/public-key")
    public AjaxResult publicKey() {
        return AjaxResult.success(apiCryptoService.getPublicKey());
    }
}

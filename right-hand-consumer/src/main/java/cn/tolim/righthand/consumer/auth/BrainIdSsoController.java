package cn.tolim.righthand.consumer.auth;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.core.service.TokenService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.consumer.auth.dto.BrainIdLogoutUrlRequest;
import cn.tolim.righthand.consumer.auth.dto.BrainIdLogoutUrlResponse;
import cn.tolim.righthand.core.security.sso.BrainIdSsoService;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "BrainID sign-in", description = "Unified sign-in via BrainID OIDC")
@RestController
@RequestMapping(API_PATH + "/auth")
public class BrainIdSsoController {

    private final BrainIdSsoService ssoService;
    private final TokenService tokenService;

    public BrainIdSsoController(BrainIdSsoService ssoService, TokenService tokenService) {
        this.ssoService = ssoService;
        this.tokenService = tokenService;
    }

    @Anonymous
    @Operation(summary = "Redirects to BrainID sign-in")
    @GetMapping("/brainid/login")
    public void login(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.sendRedirect(ssoService.buildAuthorizationUrl(request));
    }

    @Anonymous
    @Operation(summary = "BrainID sign-in callback")
    @GetMapping("/brainid/callback")
    public void callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            HttpServletRequest request,
            HttpServletResponse response)
            throws IOException {
        response.sendRedirect(ssoService.completeLogin(code, state, request));
    }

    @Operation(summary = "Builds BrainID end-session URL")
    @PostMapping("/brainid/logout-url")
    public AjaxResult logoutUrl(@Valid @RequestBody BrainIdLogoutUrlRequest request) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        String sessionToken = loginUser == null ? null : loginUser.getToken();
        String logoutUrl = ssoService.buildLogoutUrl(sessionToken, request.returnTo());
        return AjaxResult.success(new BrainIdLogoutUrlResponse(logoutUrl));
    }

    @Operation(summary = "Log out")
    @PostMapping("/logout")
    public AjaxResult logout() {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser != null) {
            ssoService.clearLogoutToken(loginUser.getToken());
            tokenService.delLoginUser(loginUser.getToken());
        }
        return AjaxResult.success(Messages.get("message.consumer.auth.brain_id_sso_controller.1"));
    }
}

package cn.tolim.righthand.mgt.tokendance;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.tokendance.model.TokenDanceAccountModels;
import cn.tolim.righthand.application.core.tokendance.service.ITokenDanceAccountService;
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
@RequestMapping(API_PATH + "/tokendance")
@RequiredArgsConstructor
@Tag(name = "TokenDance account", description = "TokenDance credential authorization and balance management")
public class TokenDanceAccountController extends BaseController {
    private final ITokenDanceAccountService accountService;

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    @PostMapping("/providers/{providerId}/oauth/authorizations")
    @Operation(
            summary = "Initiates API Key authorization",
            description = "Initiates callback or Headless authorization using S256 PKCE")
    public AjaxResult startAuthorization(
            @PathVariable Long providerId,
            @RequestBody(required = false) TokenDanceAccountModels.AuthorizationStartRequest request) {
        return success(accountService.startAuthorization(providerId, getUserId(), getUsername(), request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    @PostMapping("/providers/{providerId}/oauth/authorizations/complete")
    @Operation(
            summary = "Complete API Key authorization",
            description =
                    "Exchanges a one-time authorization code from a browser callback or manual copy; the full Key is stored only on the server")
    public AjaxResult completeAuthorization(
            @PathVariable Long providerId, @RequestBody TokenDanceAccountModels.AuthorizationCompleteRequest request) {
        return success(accountService.completeAuthorization(providerId, getUserId(), getUsername(), request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:query')")
    @GetMapping("/providers/{providerId}/oauth/authorizations/{authorizationRef}")
    @Operation(summary = "Queries authorization status")
    public AjaxResult authorizationStatus(@PathVariable Long providerId, @PathVariable String authorizationRef) {
        return success(accountService.authorizationStatus(providerId, getUserId(), authorizationRef));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:query')")
    @GetMapping("/providers/{providerId}/credential")
    @Operation(
            summary = "Queries credential binding status",
            description = "Returns only the version and masked suffix; does not return the full Key")
    public AjaxResult credentialStatus(@PathVariable Long providerId) {
        return success(accountService.credentialStatus(providerId));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    @PostMapping("/providers/{providerId}/credential/revoke")
    @Operation(
            summary = "Revokes the local active credential",
            description =
                    "After revocation, neither new calls nor historical tasks pinned to that version can resolve the Key again")
    public AjaxResult revokeCredential(@PathVariable Long providerId) {
        accountService.revokeCredential(providerId, getUsername());
        return success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:query')")
    @GetMapping("/providers/{providerId}/balance")
    @Operation(
            summary = "Queries the official TokenDance balance",
            description = "Micro-units are converted to RMB only once on the server")
    public AjaxResult balance(@PathVariable Long providerId, @RequestParam(defaultValue = "false") boolean force) {
        return success(accountService.queryBalance(providerId, force));
    }
}

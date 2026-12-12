package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.identity.LocalIdentity;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import cn.tolim.righthand.request.dto.CurrentUserView;
import cn.tolim.righthand.request.web.ApiRoutes;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.DeferredCsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class SessionController {

    private final LocalIdentityService identityService;

    public SessionController(LocalIdentityService identityService) {
        this.identityService = Validate.notNull(identityService, "identityService");
    }

    @Operation(summary = "查询当前登录用户")
    @GetMapping(ApiRoutes.ME)
    public CurrentUserView me(Authentication authentication) {
        if (!(authentication.getPrincipal() instanceof OidcUser oidcUser)) {
            throw new BizException(CommunalErrorCode.UNAUTHENTICATED);
        }
        LocalIdentity identity = identityService.describe(oidcUser.getSubject())
                .orElseThrow(() -> new BizException(CommunalErrorCode.UNAUTHENTICATED));
        List<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        return CurrentUserView.of(identity, authorities);
    }

    @Operation(summary = "获取 CSRF 令牌")
    @GetMapping(ApiRoutes.SESSION + "/csrf")
    public CsrfTokenView csrf(HttpServletRequest request) {
        CsrfToken token = deferredToken(request).get();
        return new CsrfTokenView(token.getToken(), token.getHeaderName());
    }

    private static DeferredCsrfToken deferredToken(HttpServletRequest request) {
        if (request.getAttribute(DeferredCsrfToken.class.getName()) instanceof DeferredCsrfToken deferred) {
            return deferred;
        }
        throw new IllegalStateException("csrf filter did not expose a deferred token");
    }

    public record CsrfTokenView(String token, String headerName) {
    }
}

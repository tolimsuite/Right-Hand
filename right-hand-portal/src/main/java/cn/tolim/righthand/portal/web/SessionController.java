package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.identity.LocalIdentity;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import cn.tolim.righthand.request.dto.CurrentUserView;
import cn.tolim.righthand.request.web.ApiRoutes;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(ApiRoutes.ME)
public class SessionController {

    private final LocalIdentityService identityService;

    public SessionController(LocalIdentityService identityService) {
        this.identityService = Validate.notNull(identityService, "identityService");
    }

    @GetMapping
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
}

package cn.tolim.righthand.portal.config;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.identity.LocalIdentity;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.Set;

final class IdentityOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

    private static final String ROLE_PREFIX = "ROLE_";

    private final LocalIdentityService identities;
    private final Clock clock;
    private final OAuth2UserService<OidcUserRequest, OidcUser> delegate;

    IdentityOidcUserService(LocalIdentityService identities, Clock clock) {
        this(identities, clock, new OidcUserService());
    }

    IdentityOidcUserService(LocalIdentityService identities, Clock clock,
                            OAuth2UserService<OidcUserRequest, OidcUser> delegate) {
        this.identities = Validate.notNull(identities, "identities");
        this.clock = Validate.notNull(clock, "clock");
        this.delegate = Validate.notNull(delegate, "delegate");
    }

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) {
        OidcUser oidcUser = delegate.loadUser(userRequest);
        String userNameAttribute = userRequest.getClientRegistration().getProviderDetails()
                .getUserInfoEndpoint().getUserNameAttributeName();
        return new DefaultOidcUser(authorities(signIn(oidcUser)), oidcUser.getIdToken(), oidcUser.getUserInfo(),
                userNameAttribute);
    }

    private LocalIdentity signIn(OidcUser oidcUser) {
        try {
            return identities.signIn(oidcUser.getSubject(), oidcUser.getFullName(), oidcUser.getEmail(),
                    clock.instant());
        } catch (BizException rejected) {
            if (rejected.errorCode() != CommunalErrorCode.FORBIDDEN) {
                throw rejected;
            }
            throw new OAuth2AuthenticationException(new OAuth2Error("access_denied"),
                    "local account is disabled", rejected);
        }
    }

    private static Set<GrantedAuthority> authorities(LocalIdentity identity) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        for (String roleCode : identity.roleCodes()) {
            authorities.add(new SimpleGrantedAuthority(ROLE_PREFIX + roleCode));
        }
        for (String permissionCode : identity.permissionCodes()) {
            authorities.add(new SimpleGrantedAuthority(permissionCode));
        }
        return authorities;
    }
}

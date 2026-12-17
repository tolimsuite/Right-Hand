package com.righthand.identity.security;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.error.DomainException;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

@Service
public class LocalOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {
    private static final OAuth2Error INVALID_USER = new OAuth2Error("invalid_user");

    private final IdentityService identityService;

    public LocalOidcUserService(IdentityService identityService) {
        this.identityService = identityService;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) {
        try {
            LocalPrincipal principal = identityService.resolvePrincipal(userRequest.getIdToken());
            return new LocalOidcUser(userRequest.getIdToken(), principal);
        } catch (DomainException exception) {
            throw new OAuth2AuthenticationException(INVALID_USER, "OIDC user is not allowed.", exception);
        }
    }
}

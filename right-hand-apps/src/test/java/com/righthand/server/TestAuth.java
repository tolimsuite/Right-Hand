package com.righthand.server;

import com.righthand.core.security.SecurityAuthorities;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.security.LocalOidcUser;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

public final class TestAuth {
    public static final String ISSUER = "https://brainid.test";
    public static final String REGISTRATION_ID = "brainid";

    private TestAuth() {
    }

    public static RequestPostProcessor auth(String subject, String... permissions) {
        return authenticated(authentication(subject, "user", permissions));
    }

    public static RequestPostProcessor mgtAuth(String subject, String... permissions) {
        return authWithUserType(subject, "admin", permissions);
    }

    public static RequestPostProcessor authWithUserType(
            String subject, String userType, String... permissions) {
        return authenticated(authentication(subject, userType, permissions));
    }

    public static RequestPostProcessor authenticated(OAuth2AuthenticationToken authentication) {
        return request -> {
            MockHttpServletRequest withAuthentication = SecurityMockMvcRequestPostProcessors
                    .authentication(authentication).postProcessRequest(request);
            return SecurityMockMvcRequestPostProcessors.csrf().postProcessRequest(withAuthentication);
        };
    }

    public static OAuth2AuthenticationToken authentication(
            String subject, String userType, String... permissions) {
        LocalPrincipal principal = new LocalPrincipal(
                0L, ISSUER, subject, subject, null, userType, Set.of(), Set.of(permissions));
        return fromPrincipal(principal);
    }

    public static OAuth2AuthenticationToken fromPrincipal(LocalPrincipal principal) {
        LocalOidcUser user = new LocalOidcUser(
                idToken(principal.subject(), principal.userType()), principal);
        return new OAuth2AuthenticationToken(user, user.getAuthorities(), REGISTRATION_ID);
    }

    public static OidcIdToken idToken(String subject, String userType) {
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", ISSUER);
        claims.put("sub", subject);
        claims.put("preferred_username", subject);
        claims.put("user_type", userType);
        Instant now = Instant.now();
        return new OidcIdToken(
                "test-id-token-" + UUID.randomUUID(),
                now,
                now.plusSeconds(3600),
                claims);
    }

    public static List<GrantedAuthority> authorities(String userType, String... permissions) {
        List<GrantedAuthority> authorities = new ArrayList<>(Arrays.stream(permissions)
                .map(SimpleGrantedAuthority::new)
                .map(GrantedAuthority.class::cast)
                .toList());
        if ("admin".equals(userType)) {
            authorities.add(new SimpleGrantedAuthority(SecurityAuthorities.USER_TYPE_ADMIN));
        }
        return authorities;
    }
}

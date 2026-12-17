package com.righthand.identity.security;

import com.righthand.core.security.SecurityAuthorities;
import com.righthand.identity.domain.LocalPrincipal;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

public final class LocalOidcUser implements OidcUser {
    private final OidcIdToken idToken;
    private final LocalPrincipal localPrincipal;
    private final Set<GrantedAuthority> authorities;
    private final String name;

    public LocalOidcUser(OidcIdToken idToken, LocalPrincipal localPrincipal) {
        this.idToken = idToken;
        this.localPrincipal = localPrincipal;
        this.name = localPrincipal.username().isBlank()
                ? localPrincipal.subject()
                : localPrincipal.username();
        Set<GrantedAuthority> mapped = new LinkedHashSet<>();
        for (String permission : localPrincipal.permissions()) {
            mapped.add(new SimpleGrantedAuthority(permission));
        }
        if ("admin".equals(localPrincipal.userType())) {
            mapped.add(new SimpleGrantedAuthority(SecurityAuthorities.USER_TYPE_ADMIN));
        }
        this.authorities = Collections.unmodifiableSet(mapped);
    }

    public LocalPrincipal localPrincipal() {
        return localPrincipal;
    }

    @Override
    public Map<String, Object> getClaims() {
        return idToken.getClaims();
    }

    @Override
    public OidcUserInfo getUserInfo() {
        return null;
    }

    @Override
    public OidcIdToken getIdToken() {
        return idToken;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return idToken.getClaims();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getName() {
        return name;
    }
}

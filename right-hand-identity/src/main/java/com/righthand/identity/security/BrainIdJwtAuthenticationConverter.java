package com.righthand.identity.security;

import com.righthand.core.security.JwtPrincipalConverter;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class BrainIdJwtAuthenticationConverter implements JwtPrincipalConverter {
    private final IdentityService identityService;

    public BrainIdJwtAuthenticationConverter(IdentityService identityService) {
        this.identityService = identityService;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt source) {
        LocalPrincipal principal = identityService.resolvePrincipal(source);
        List<GrantedAuthority> authorities = principal.permissions().stream()
                .<GrantedAuthority>map(SimpleGrantedAuthority::new)
                .toList();
        String name = principal.username().isBlank() ? principal.subject() : principal.username();
        return new JwtAuthenticationToken(source, authorities, name);
    }
}

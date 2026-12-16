package com.righthand.server;

import java.util.Arrays;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

public final class TestJwt {
    public static final String ISSUER = "https://brainid.test";

    private TestJwt() {
    }

    public static JwtRequestPostProcessor auth(String subject, String... permissions) {
        GrantedAuthority[] authorities = Arrays.stream(permissions)
                .map(SimpleGrantedAuthority::new)
                .toArray(GrantedAuthority[]::new);
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(jwt -> jwt.issuer(ISSUER).subject(subject).claim("preferred_username", subject))
                .authorities(authorities);
    }
}

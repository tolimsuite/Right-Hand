package com.righthand.server;

import static com.righthand.server.TestJwt.auth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.righthand.identity.security.BrainIdJwtAuthenticationConverter;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IdentityIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BrainIdJwtAuthenticationConverter converter;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void meCreatesLocalPrincipalFromBrainIdClaims() throws Exception {
        String subject = "user-" + UUID.randomUUID();
        mockMvc.perform(get("/api/v1/identity/me").with(auth(subject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value(subject))
                .andExpect(jsonPath("$.username").value(subject))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.permissions").isArray());
    }

    @Test
    void converterExposesOnlyLocalPermissionsAsAuthorities() {
        String subject = "converter-" + UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("unit-token")
                .header("alg", "none")
                .issuer(TestJwt.ISSUER)
                .subject(subject)
                .claim("preferred_username", "local-" + subject)
                .build();
        AbstractAuthenticationToken token = converter.convert(jwt);
        Set<String> authorities = token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(java.util.stream.Collectors.toSet());
        assertThat(token.getName()).isEqualTo("local-" + subject);
        assertThat(authorities).contains("project:write", "canvas:write", "generation:submit", "billing:read");
        assertThat(authorities).doesNotContain("model:manage");
    }

    @Test
    void bootstrapAdminSubjectReceivesAdminRoleAndPermissions() {
        Jwt jwt = Jwt.withTokenValue("admin-token")
                .header("alg", "none")
                .issuer(TestJwt.ISSUER)
                .subject("admin-subject")
                .build();
        AbstractAuthenticationToken token = converter.convert(jwt);
        assertThat(token.getAuthorities().stream().map(GrantedAuthority::getAuthority))
                .contains("model:manage");
    }

    @Test
    void unauthenticatedRequestUsesSingleErrorEnvelope() throws Exception {
        mockMvc.perform(get("/api/v1/identity/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication is required."))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void endpointPermissionIsDeniedWithoutLocalAuthority() throws Exception {
        mockMvc.perform(get("/api/v1/projects").with(auth("no-permission-" + UUID.randomUUID())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void removedRolesAreNotRegrantedOnNextRequest() {
        String subject = "revoked-" + UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("revoked-token")
                .header("alg", "none")
                .issuer(TestJwt.ISSUER)
                .subject(subject)
                .build();
        assertThat(converter.convert(jwt).getAuthorities()).isNotEmpty();

        jdbcTemplate.update(
                "delete from rh_identity_user_role where user_id = (select id from rh_identity_user where issuer = ? and subject = ?)",
                TestJwt.ISSUER,
                subject);

        assertThat(converter.convert(jwt).getAuthorities()).isEmpty();
    }
}

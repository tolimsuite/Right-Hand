package com.righthand.server;

import static com.righthand.support.ApiPaths.API_PATH;
import static com.righthand.server.TestAuth.auth;
import static com.righthand.server.TestAuth.authWithUserType;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.righthand.core.security.SecurityAuthorities;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IdentityIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IdentityService identityService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void meCreatesLocalPrincipalFromBrainIdClaims() throws Exception {
        String subject = "user-" + UUID.randomUUID();
        mockMvc.perform(get(API_PATH + "/identity/me").with(auth(subject)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value(subject))
                .andExpect(jsonPath("$.username").value(subject))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.permissions").isArray());
    }

    @Test
    void meReturnsTheUserTypeFromTheBrainIdClaim() throws Exception {
        String subject = "user-type-" + UUID.randomUUID();
        mockMvc.perform(get(API_PATH + "/identity/me").with(authWithUserType(subject, "admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userType").value("admin"));
    }

    @Test
    void userTypeClaimIsUpdatedWhenTheOidcLoginChanges() throws Exception {
        String subject = "user-type-change-" + UUID.randomUUID();
        mockMvc.perform(get(API_PATH + "/identity/me").with(authWithUserType(subject, "user")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userType").value("user"));
        mockMvc.perform(get(API_PATH + "/identity/me").with(authWithUserType(subject, "admin")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userType").value("admin"));
    }

    @Test
    void adminUserTypeReceivesManagementAuthorityAndPermissions() throws Exception {
        String subject = "user-type-admin-access-" + UUID.randomUUID();
        OAuth2AuthenticationToken token = TestAuth.fromPrincipal(
                identityService.resolvePrincipal(TestAuth.idToken(subject, "admin")));
        Set<String> authorities = authorityNames(token);
        assertThat(authorities).contains(
                SecurityAuthorities.USER_TYPE_ADMIN,
                "mgt:manage", "billing:adjust", "billing:refund",
                "notification:manage", "sandbox:manage", "assistant:mgt");

        mockMvc.perform(get(API_PATH + "/mgt/settings").with(TestAuth.authenticated(token)))
                .andExpect(status().isOk());
    }

    @Test
    void userTypeUserIsDeniedManagementBackendEvenWithMgtPermission() throws Exception {
        var caller = authWithUserType(
                "user-type-blocked-" + UUID.randomUUID(), "user", "mgt:manage");
        mockMvc.perform(get(API_PATH + "/mgt/settings").with(caller))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void oidcPrincipalExposesOnlyLocalPermissionsAsAuthorities() {
        String subject = "converter-" + UUID.randomUUID();
        OAuth2AuthenticationToken token = TestAuth.fromPrincipal(
                identityService.resolvePrincipal(TestAuth.idToken(subject, "user")));
        Set<String> authorities = authorityNames(token);
        assertThat(token.getName()).isEqualTo(subject);
        assertThat(authorities).contains("project:write", "canvas:write", "generation:submit", "billing:read");
        assertThat(authorities).doesNotContain("model:manage");
    }

    @Test
    void bootstrapMgtSubjectReceivesMgtRoleAndPermissions() {
        OAuth2AuthenticationToken token = TestAuth.fromPrincipal(
                identityService.resolvePrincipal(TestAuth.idToken("mgt-subject", "user")));
        assertThat(authorityNames(token)).contains("model:manage");
    }

    @Test
    void unauthenticatedRequestUsesSingleErrorEnvelope() throws Exception {
        mockMvc.perform(get(API_PATH + "/identity/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication is required."))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void endpointPermissionIsDeniedWithoutLocalAuthority() throws Exception {
        mockMvc.perform(get(API_PATH + "/projects").with(auth("no-permission-" + UUID.randomUUID())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void removedRolesAreNotGrantedToNewOidcLogin() {
        String subject = "revoked-" + UUID.randomUUID();
        LocalPrincipal initial = identityService.resolvePrincipal(TestAuth.idToken(subject, "user"));
        assertThat(TestAuth.fromPrincipal(initial).getAuthorities()).isNotEmpty();

        jdbcTemplate.update(
                "delete from rh_identity_user_role where user_id = (select id from rh_identity_user where issuer = ? and subject = ?)",
                TestAuth.ISSUER,
                subject);

        LocalPrincipal resolved = identityService.resolvePrincipal(TestAuth.idToken(subject, "user"));
        assertThat(TestAuth.fromPrincipal(resolved).getAuthorities()).isEmpty();
    }

    private static Set<String> authorityNames(OAuth2AuthenticationToken token) {
        return token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(java.util.stream.Collectors.toSet());
    }
}

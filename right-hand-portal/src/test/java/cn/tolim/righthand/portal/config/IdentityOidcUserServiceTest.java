package cn.tolim.righthand.portal.config;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import cn.tolim.righthand.domain.identity.Role;
import cn.tolim.righthand.domain.identity.RoleCodes;
import cn.tolim.righthand.domain.identity.RoleRepository;
import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.domain.identity.UserStatus;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IdentityOidcUserServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final LocalIdentityService identities = new LocalIdentityService(users, roles);
    @SuppressWarnings("unchecked")
    private final OAuth2UserService<OidcUserRequest, OidcUser> delegate = mock(OAuth2UserService.class);
    private final IdentityOidcUserService service = new IdentityOidcUserService(identities,
            Clock.fixed(NOW, ZoneOffset.UTC), delegate);

    @Test
    void provisionsTheLocalUserAndGrantsRoleAndPermissionAuthorities() {
        OidcUser oidcUser = oidcUser("sub-1");
        when(delegate.loadUser(any())).thenReturn(oidcUser);
        when(users.findByBrainIdSubject("sub-1")).thenReturn(Optional.empty());
        when(users.insertIfAbsent(any())).thenReturn(true);
        when(roles.findByCode(RoleCodes.USER))
                .thenReturn(Optional.of(new Role(Id.generate(), RoleCodes.USER, "User")));
        when(roles.roleCodesOf(any())).thenReturn(Set.of(RoleCodes.USER));
        when(roles.permissionCodesOf(any())).thenReturn(Set.of());

        OidcUser principal = service.loadUser(oidcUserRequest());

        assertEquals("sub-1", principal.getName());
        assertEquals(Set.of("ROLE_USER"), authorityValues(principal));
    }

    @Test
    void carriesPermissionCodesAsAuthoritiesForTheManagementConsole() {
        OidcUser oidcUser = oidcUser("sub-1");
        when(delegate.loadUser(any())).thenReturn(oidcUser);
        User user = User.register("sub-1", "Alice", null, NOW);
        when(users.findByBrainIdSubject("sub-1")).thenReturn(Optional.of(user));
        when(roles.roleCodesOf(user.userId())).thenReturn(Set.of(RoleCodes.ADMIN));
        when(roles.permissionCodesOf(user.userId())).thenReturn(Set.of("mgt.access", "audit.read"));

        OidcUser principal = service.loadUser(oidcUserRequest());

        assertTrue(authorityValues(principal).containsAll(Set.of("ROLE_ADMIN", "mgt.access", "audit.read")));
    }

    @Test
    void rejectsDisabledLocalAccounts() {
        OidcUser oidcUser = oidcUser("sub-1");
        when(delegate.loadUser(any())).thenReturn(oidcUser);
        User disabled = User.register("sub-1", "Alice", null, NOW).withStatus(UserStatus.DISABLED, NOW);
        when(users.findByBrainIdSubject("sub-1")).thenReturn(Optional.of(disabled));

        OAuth2AuthenticationException exception = assertThrows(OAuth2AuthenticationException.class,
                () -> service.loadUser(oidcUserRequest()));

        assertEquals("access_denied", exception.getError().getErrorCode());
    }

    private static Set<String> authorityValues(OidcUser principal) {
        return principal.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .collect(java.util.stream.Collectors.toSet());
    }

    private static OidcUser oidcUser(String subject) {
        OidcIdToken idToken = mock(OidcIdToken.class);
        when(idToken.getClaims()).thenReturn(Map.of("sub", subject));
        when(idToken.getSubject()).thenReturn(subject);
        OidcUser oidcUser = mock(OidcUser.class);
        when(oidcUser.getSubject()).thenReturn(subject);
        when(oidcUser.getFullName()).thenReturn("Alice");
        when(oidcUser.getEmail()).thenReturn("alice@example.com");
        when(oidcUser.getIdToken()).thenReturn(idToken);
        when(oidcUser.getUserInfo()).thenReturn(null);
        return oidcUser;
    }

    private static OidcUserRequest oidcUserRequest() {
        ClientRegistration registration = ClientRegistration.withRegistrationId("portal")
                .clientId("portal")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("https://idp.example.com/oauth2/authorize")
                .tokenUri("https://idp.example.com/oauth2/token")
                .jwkSetUri("https://idp.example.com/oauth2/jwks")
                .userInfoUri("https://idp.example.com/userinfo")
                .userNameAttributeName("sub")
                .clientName("portal")
                .build();
        OAuth2AccessToken accessToken = mock(OAuth2AccessToken.class);
        when(accessToken.getTokenValue()).thenReturn("access-token");
        OidcIdToken idToken = mock(OidcIdToken.class);
        when(idToken.getTokenValue()).thenReturn("id-token");
        return new OidcUserRequest(registration, accessToken, idToken);
    }
}

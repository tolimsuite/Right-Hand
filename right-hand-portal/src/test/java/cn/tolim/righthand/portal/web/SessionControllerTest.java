package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.identity.RoleCodes;
import cn.tolim.righthand.domain.identity.RoleRepository;
import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.request.dto.CurrentUserView;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SessionControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final SessionController controller =
            new SessionController(new LocalIdentityService(users, roles));

    @Test
    void reportsTheLocalIdentityBehindTheOidcPrincipal() {
        User user = User.register("sub-1", "Alice", "alice@example.com", NOW);
        when(users.findByBrainIdSubject("sub-1")).thenReturn(Optional.of(user));
        when(roles.roleCodesOf(user.userId())).thenReturn(Set.of(RoleCodes.ADMIN));
        when(roles.permissionCodesOf(user.userId())).thenReturn(Set.of(PermissionCodes.MGT_ACCESS));

        CurrentUserView view = controller.me(authentication(oidcUser("sub-1")));

        assertEquals(user.userId().value(), view.userId());
        assertEquals("Alice", view.name());
        assertEquals("sub-1", view.subject());
        assertEquals("alice@example.com", view.email());
        assertEquals("ACTIVE", view.status());
        assertEquals(List.of(RoleCodes.ADMIN), view.roles());
        assertEquals(List.of(PermissionCodes.MGT_ACCESS), view.permissions());
        assertEquals(List.of("ROLE_ADMIN", PermissionCodes.MGT_ACCESS), view.authorities());
    }

    @Test
    void rejectsASessionWithoutALocalUser() {
        when(users.findByBrainIdSubject("sub-2")).thenReturn(Optional.empty());

        BizException exception = assertThrows(BizException.class,
                () -> controller.me(authentication(oidcUser("sub-2"))));

        assertEquals(CommunalErrorCode.UNAUTHENTICATED, exception.errorCode());
    }

    @Test
    void rejectsANonOidcPrincipal() {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn("alice");

        BizException exception = assertThrows(BizException.class, () -> controller.me(authentication));

        assertEquals(CommunalErrorCode.UNAUTHENTICATED, exception.errorCode());
    }

    private static OidcUser oidcUser(String subject) {
        OidcUser oidcUser = mock(OidcUser.class);
        when(oidcUser.getSubject()).thenReturn(subject);
        return oidcUser;
    }

    private static Authentication authentication(OidcUser oidcUser) {
        String subject = oidcUser.getSubject();
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(oidcUser);
        when(authentication.getName()).thenReturn(subject);
        doReturn(List.of(new SimpleGrantedAuthority("ROLE_ADMIN"),
                new SimpleGrantedAuthority(PermissionCodes.MGT_ACCESS))).when(authentication).getAuthorities();
        return authentication;
    }
}

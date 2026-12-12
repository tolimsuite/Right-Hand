package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalIdentityServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Role USER_ROLE = new Role(Id.generate(), RoleCodes.USER, "User");
    private static final Role ADMIN_ROLE = new Role(Id.generate(), RoleCodes.ADMIN, "Administrator");

    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryRoleRepository roles =
            new InMemoryRoleRepository(List.of(ADMIN_ROLE, USER_ROLE), List.of());
    private final LocalIdentityService service = new LocalIdentityService(users, roles);

    @Test
    void firstSignInProvisionsAnActiveUserWithTheDefaultRole() {
        LocalIdentity identity = service.signIn("sub-1", "Alice", "alice@example.com", NOW);

        assertEquals("sub-1", identity.user().brainIdSubject());
        assertEquals("Alice", identity.user().name());
        assertEquals("alice@example.com", identity.user().email());
        assertEquals(UserStatus.ACTIVE, identity.user().status());
        assertEquals(Set.of(RoleCodes.USER), identity.roleCodes());
        assertTrue(identity.permissionCodes().isEmpty());
        assertTrue(users.findByBrainIdSubject("sub-1").isPresent());
    }

    @Test
    void firstSignInGrantsThePermissionsOfTheDefaultRole() {
        roles.grant(RoleCodes.USER, "portal.access");
        roles.grant(RoleCodes.ADMIN, PermissionCodes.MGT_ACCESS);

        LocalIdentity identity = service.signIn("sub-1", "Alice", null, NOW);

        assertEquals(Set.of("portal.access"), identity.permissionCodes());
    }

    @Test
    void firstSignInWithoutASeededDefaultRoleKeepsTheUserRoleless() {
        InMemoryRoleRepository emptyRoles = new InMemoryRoleRepository(List.of(), List.of());
        LocalIdentityService withoutRoles = new LocalIdentityService(users, emptyRoles);

        LocalIdentity identity = withoutRoles.signIn("sub-1", "Alice", null, NOW);

        assertTrue(identity.roleCodes().isEmpty());
    }

    @Test
    void bootstrapAdminSubjectsReceiveTheAdminRoleOnFirstSignIn() {
        LocalIdentityService bootstrap = new LocalIdentityService(users, roles, Set.of("sub-admin"));

        LocalIdentity identity = bootstrap.signIn("sub-admin", "Root", null, NOW);

        assertEquals(Set.of(RoleCodes.ADMIN), identity.roleCodes());
    }

    @Test
    void configuredSubjectsOutsideTheBootstrapListKeepTheDefaultRole() {
        LocalIdentityService bootstrap = new LocalIdentityService(users, roles, Set.of("sub-admin"));

        LocalIdentity identity = bootstrap.signIn("sub-1", "Alice", null, NOW);

        assertEquals(Set.of(RoleCodes.USER), identity.roleCodes());
    }

    @Test
    void bootstrapAdminsAreNotEscalatedWhenAlreadyProvisioned() {
        LocalIdentity first = service.signIn("sub-1", "Alice", null, NOW);
        LocalIdentityService bootstrap = new LocalIdentityService(users, roles, Set.of("sub-1"));

        LocalIdentity again = bootstrap.signIn("sub-1", "Alice", null, NOW.plusSeconds(60));

        assertEquals(first.user().userId(), again.user().userId());
        assertEquals(Set.of(RoleCodes.USER), again.roleCodes());
    }

    @Test
    void repeatedSignInRefreshesTheProviderProfileOnce() {
        LocalIdentity first = service.signIn("sub-1", "Alice", "alice@example.com", NOW);
        LocalIdentity renamed = service.signIn("sub-1", "Alice Cooper", "alice.cooper@example.com",
                NOW.plusSeconds(60));
        LocalIdentity unchanged = service.signIn("sub-1", "Alice Cooper", "alice.cooper@example.com",
                NOW.plusSeconds(120));

        assertEquals(first.user().userId(), renamed.user().userId());
        assertEquals("Alice Cooper", renamed.user().name());
        assertEquals("alice.cooper@example.com", renamed.user().email());
        assertEquals(NOW, renamed.user().createdAt());
        assertEquals(NOW.plusSeconds(60), renamed.user().updatedAt());
        assertEquals(NOW.plusSeconds(60), unchanged.user().updatedAt());
        assertEquals(1, users.all().size());
    }

    @Test
    void signInAdoptsTheExistingUserWhenAnotherRequestProvisionedFirst() {
        User existing = User.register("sub-1", "Alice", "alice@example.com", NOW);
        users.insertIfAbsent(existing);

        LocalIdentity identity = service.signIn("sub-1", "Alice", "alice@example.com", NOW.plusSeconds(60));

        assertEquals(existing.userId(), identity.user().userId());
        assertEquals(1, users.all().size());
    }

    @Test
    void signInRejectsADisabledUser() {
        LocalIdentity identity = service.signIn("sub-1", "Alice", null, NOW);
        users.updateStatus(identity.user().userId(), UserStatus.DISABLED, NOW);

        BizException exception = assertThrows(BizException.class,
                () -> service.signIn("sub-1", "Alice", null, NOW.plusSeconds(60)));

        assertEquals(CommunalErrorCode.FORBIDDEN, exception.errorCode());
    }

    @Test
    void signInRejectsABlankSubject() {
        BizException exception = assertThrows(BizException.class,
                () -> service.signIn(" ", "Alice", null, NOW));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void describeReturnsTheStoredIdentity() {
        LocalIdentity signedIn = service.signIn("sub-1", "Alice", null, NOW);

        Optional<LocalIdentity> described = service.describe("sub-1");

        assertTrue(described.isPresent());
        assertEquals(signedIn.user().userId(), described.orElseThrow().user().userId());
        assertEquals(Set.of(RoleCodes.USER), described.orElseThrow().roleCodes());
    }

    @Test
    void describeReturnsEmptyForAnUnknownSubject() {
        assertTrue(service.describe("sub-unknown").isEmpty());
    }
}

package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdentityAdministrationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Role ADMIN_ROLE = new Role(Id.generate(), RoleCodes.ADMIN, "Administrator");
    private static final Role USER_ROLE = new Role(Id.generate(), RoleCodes.USER, "User");
    private static final Permission AUDIT = new Permission(PermissionCodes.AUDIT_READ, "Read audit events");

    private final MutableClock clock = new MutableClock(NOW);
    private final InMemoryUserRepository users = new InMemoryUserRepository();
    private final InMemoryRoleRepository roles =
            new InMemoryRoleRepository(List.of(ADMIN_ROLE, USER_ROLE), List.of(AUDIT));
    private final RecordingSessionRevocation sessionRevocations = new RecordingSessionRevocation();
    private final IdentityAdministrationService service =
            new IdentityAdministrationService(users, roles, clock, sessionRevocations);

    @Test
    void pageUsersReportsEachUsersRoles() {
        User alice = provision("sub-1", "Alice");
        User bob = provision("sub-2", "Bob");
        roles.assign(alice.userId(), ADMIN_ROLE.roleId(), NOW);

        PageResponse<UserSummary> page = service.pageUsers(PageRequest.of(0, 10));

        assertEquals(2, page.total());
        assertEquals(2, page.items().size());
        assertEquals(1, page.items().stream()
                .filter(summary -> summary.user().userId().equals(alice.userId()))
                .filter(summary -> summary.roleCodes().equals(Set.of(RoleCodes.ADMIN)))
                .count());
        assertEquals(Set.of(), page.items().stream()
                .filter(summary -> summary.user().userId().equals(bob.userId()))
                .findFirst()
                .orElseThrow()
                .roleCodes());
    }

    @Test
    void changeStatusDisablesTheUserOnce() {
        User alice = provision("sub-1", "Alice");

        UserSummary disabled = service.changeStatus(alice.userId(), UserStatus.DISABLED);
        clock.advance(java.time.Duration.ofMinutes(1));
        UserSummary again = service.changeStatus(alice.userId(), UserStatus.DISABLED);

        assertEquals(UserStatus.DISABLED, disabled.user().status());
        assertEquals(NOW, disabled.user().updatedAt());
        assertEquals(NOW, again.user().updatedAt());
        assertEquals(NOW, nowStored(alice.userId()).updatedAt());
    }

    @Test
    void changeStatusRejectsAnUnknownUser() {
        BizException exception = assertThrows(BizException.class,
                () -> service.changeStatus(Id.generate(), UserStatus.DISABLED));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    @Test
    void disablingAUserRevokesTheSubjectsSessions() {
        User alice = provision("sub-1", "Alice");

        service.changeStatus(alice.userId(), UserStatus.DISABLED);

        assertEquals(List.of("sub-1"), sessionRevocations.revokedSubjects());
    }

    @Test
    void enablingAUserKeepsSessionsAlive() {
        User alice = provision("sub-1", "Alice");
        service.changeStatus(alice.userId(), UserStatus.DISABLED);

        service.changeStatus(alice.userId(), UserStatus.ACTIVE);

        assertEquals(List.of("sub-1"), sessionRevocations.revokedSubjects());
    }

    @Test
    void assigningARoleGrantsItsPermissions() {
        User alice = provision("sub-1", "Alice");
        roles.grant(RoleCodes.ADMIN, PermissionCodes.MGT_ACCESS, PermissionCodes.AUDIT_READ);

        UserSummary assigned = service.assignRole(alice.userId(), RoleCodes.ADMIN);

        assertEquals(Set.of(RoleCodes.ADMIN), assigned.roleCodes());
        assertEquals(Set.of(PermissionCodes.MGT_ACCESS, PermissionCodes.AUDIT_READ),
                roles.permissionCodesOf(alice.userId()));
    }

    @Test
    void assigningAnUnknownRoleIsNotFound() {
        User alice = provision("sub-1", "Alice");

        BizException exception = assertThrows(BizException.class,
                () -> service.assignRole(alice.userId(), "OWNER"));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    @Test
    void revokingARoleRemovesIt() {
        User alice = provision("sub-1", "Alice");
        service.assignRole(alice.userId(), RoleCodes.ADMIN);

        UserSummary revoked = service.revokeRole(alice.userId(), RoleCodes.ADMIN);

        assertFalse(revoked.roleCodes().contains(RoleCodes.ADMIN));
        assertTrue(roles.roleCodesOf(alice.userId()).isEmpty());
    }

    @Test
    void listingReportsTheSeededRolesAndPermissions() {
        assertEquals(List.of(ADMIN_ROLE, USER_ROLE), service.listRoles());
        assertEquals(List.of(AUDIT), service.listPermissions());
    }

    @Test
    void rejectsAMissingStatus() {
        User alice = provision("sub-1", "Alice");

        BizException exception = assertThrows(BizException.class,
                () -> service.changeStatus(alice.userId(), null));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    private User provision(String brainIdSubject, String name) {
        User user = User.register(brainIdSubject, name, null, clock.instant());
        users.insertIfAbsent(user);
        return user;
    }

    private User nowStored(Id userId) {
        return users.findById(userId).orElseThrow();
    }

    private static final class RecordingSessionRevocation implements SessionRevocation {

        private final List<String> revoked = new ArrayList<>();

        @Override
        public void revokeAll(String brainIdSubject) {
            revoked.add(brainIdSubject);
        }

        private List<String> revokedSubjects() {
            return List.copyOf(revoked);
        }
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(java.time.Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}

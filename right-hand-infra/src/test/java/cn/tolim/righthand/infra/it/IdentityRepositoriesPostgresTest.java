package cn.tolim.righthand.infra.it;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.identity.IdentityAdministrationService;
import cn.tolim.righthand.domain.identity.LocalIdentity;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.identity.Permission;
import cn.tolim.righthand.domain.identity.Role;
import cn.tolim.righthand.domain.identity.RoleCodes;
import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserStatus;
import cn.tolim.righthand.domain.identity.UserSummary;
import cn.tolim.righthand.infra.identity.JdbcRoleRepository;
import cn.tolim.righthand.infra.identity.JdbcUserRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class IdentityRepositoriesPostgresTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;

    @BeforeAll
    static void migrateAndOpenClient() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    @Test
    void firstSignInPersistsTheUserWithTheSeededDefaultRole() {
        String subject = uniqueSubject();
        LocalIdentityService service = identityService();

        LocalIdentity identity = service.signIn(subject, "Alice", "alice@example.com", NOW);

        assertEquals(Set.of(RoleCodes.USER), identity.roleCodes());
        assertTrue(identity.permissionCodes().isEmpty());
        assertEquals(UserStatus.ACTIVE, identity.user().status());
        assertEquals(identity.user(), new JdbcUserRepository(jdbc).findByBrainIdSubject(subject).orElseThrow());
    }

    @Test
    void signInKeepsOneRowPerProviderSubject() {
        String subject = uniqueSubject();
        LocalIdentityService service = identityService();

        LocalIdentity first = service.signIn(subject, "Alice", null, NOW);
        LocalIdentity second = service.signIn(subject, "Alice Cooper", "alice.cooper@example.com",
                NOW.plusSeconds(60));

        assertEquals(first.user().userId(), second.user().userId());
        assertEquals("Alice Cooper", second.user().name());
        assertEquals(NOW.plusSeconds(60), second.user().updatedAt());
        assertEquals(NOW, second.user().createdAt());
    }

    @Test
    void signInRejectsADisabledUser() {
        String subject = uniqueSubject();
        LocalIdentityService service = identityService();
        LocalIdentity identity = service.signIn(subject, "Alice", null, NOW);
        new JdbcUserRepository(jdbc).updateStatus(identity.user().userId(), UserStatus.DISABLED, NOW);

        BizException exception = assertThrows(BizException.class,
                () -> service.signIn(subject, "Alice", null, NOW.plusSeconds(60)));

        assertEquals(CommunalErrorCode.FORBIDDEN, exception.errorCode());
    }

    @Test
    void theSeededAdminRoleGrantsEveryManagementPermission() {
        String subject = uniqueSubject();
        LocalIdentityService service = identityService();
        LocalIdentity identity = service.signIn(subject, "Alice", null, NOW);

        IdentityAdministrationService administration = new IdentityAdministrationService(
                new JdbcUserRepository(jdbc), new JdbcRoleRepository(jdbc), Clock.fixed(NOW, ZoneOffset.UTC));
        UserSummary assigned = administration.assignRole(identity.user().userId(), RoleCodes.ADMIN);

        assertEquals(Set.of(RoleCodes.ADMIN, RoleCodes.USER), assigned.roleCodes());
        assertEquals(Set.of(PermissionCodes.MGT_ACCESS, PermissionCodes.IDENTITY_READ,
                        PermissionCodes.IDENTITY_ADMIN, PermissionCodes.AUDIT_READ,
                        PermissionCodes.APPROVAL_ADMIN, PermissionCodes.BILLING_ADMIN,
                        PermissionCodes.CHANNEL_ADMIN, PermissionCodes.PLUGIN_ADMIN,
                        PermissionCodes.PROTOCOL_ADMIN),
                service.describe(subject).orElseThrow().permissionCodes());
    }

    @Test
    void revokingARoleRemovesItsPermissions() {
        String subject = uniqueSubject();
        LocalIdentityService service = identityService();
        LocalIdentity identity = service.signIn(subject, "Alice", null, NOW);
        IdentityAdministrationService administration = new IdentityAdministrationService(
                new JdbcUserRepository(jdbc), new JdbcRoleRepository(jdbc), Clock.fixed(NOW, ZoneOffset.UTC));
        administration.assignRole(identity.user().userId(), RoleCodes.ADMIN);

        UserSummary revoked = administration.revokeRole(identity.user().userId(), RoleCodes.ADMIN);

        assertEquals(Set.of(RoleCodes.USER), revoked.roleCodes());
        assertTrue(service.describe(subject).orElseThrow().permissionCodes().isEmpty());
    }

    @Test
    void revokingAnAssignmentTwiceKeepsTheUserValid() {
        String subject = uniqueSubject();
        LocalIdentityService service = identityService();
        LocalIdentity identity = service.signIn(subject, "Alice", null, NOW);
        IdentityAdministrationService administration = new IdentityAdministrationService(
                new JdbcUserRepository(jdbc), new JdbcRoleRepository(jdbc), Clock.fixed(NOW, ZoneOffset.UTC));
        administration.assignRole(identity.user().userId(), RoleCodes.ADMIN);
        administration.revokeRole(identity.user().userId(), RoleCodes.ADMIN);

        UserSummary revoked = administration.revokeRole(identity.user().userId(), RoleCodes.ADMIN);

        assertEquals(Set.of(RoleCodes.USER), revoked.roleCodes());
    }

    @Test
    void pagesAndSummarizesUsersNewestFirst() {
        JdbcUserRepository users = new JdbcUserRepository(jdbc);
        JdbcRoleRepository roles = new JdbcRoleRepository(jdbc);
        Instant latest = Instant.parse("2031-01-01T00:03:00Z");
        User newest = register(users, "2031-01-01T00:03:00Z");
        User middle = register(users, "2031-01-01T00:02:00Z");
        User oldest = register(users, "2031-01-01T00:01:00Z");
        roles.assign(newest.userId(), roles.findByCode(RoleCodes.ADMIN).orElseThrow().roleId(), latest);

        PageResponse<UserSummary> page = new IdentityAdministrationService(users, roles,
                Clock.fixed(latest, ZoneOffset.UTC)).pageUsers(PageRequest.of(0, 2));

        assertEquals(2, page.items().size());
        assertTrue(page.total() >= 3);
        assertEquals(Set.of(newest.userId(), middle.userId()), setOfUserIds(page));
        assertTrue(page.hasNext());
        assertEquals(Set.of(RoleCodes.ADMIN), page.items().stream()
                .filter(summary -> summary.user().userId().equals(newest.userId()))
                .findFirst()
                .orElseThrow()
                .roleCodes());
        assertTrue(users.findById(oldest.userId()).isPresent());
    }

    @Test
    void listingReportsTheSeededRolesAndPermissions() {
        JdbcRoleRepository roles = new JdbcRoleRepository(jdbc);

        assertEquals(List.of(RoleCodes.ADMIN, RoleCodes.USER),
                roles.findAll().stream().map(Role::code).toList());
        assertEquals(List.of("approval.admin", "audit.read", "billing.admin", "channel.admin", "identity.admin",
                        "identity.read", "mgt.access", "plugin.admin", "protocol.admin"),
                roles.findAllPermissions().stream().map(Permission::code).toList());
    }

    @Test
    void schemaRejectsDuplicateSubjectsAndUnknownStatuses() throws SQLException {
        String subject = uniqueSubject();
        insertRaw(subject, "ACTIVE");

        assertEquals(1, countOf(subject));
        assertThrows(SQLException.class, () -> insertRaw(subject, "ACTIVE"));
        assertThrows(SQLException.class, () -> insertRaw(uniqueSubject(), "DELETED"));
    }

    private static LocalIdentityService identityService() {
        return new LocalIdentityService(new JdbcUserRepository(jdbc), new JdbcRoleRepository(jdbc));
    }

    private static User register(JdbcUserRepository users, String createdAt) {
        User user = User.register(uniqueSubject(), "User " + createdAt, null, Instant.parse(createdAt));
        assertTrue(users.insertIfAbsent(user));
        return user;
    }

    private static Set<Id> setOfUserIds(PageResponse<UserSummary> page) {
        return page.items().stream().map(summary -> summary.user().userId()).collect(java.util.stream.Collectors.toSet());
    }

    private static String uniqueSubject() {
        return "subject-" + UUID.randomUUID();
    }

    private static void insertRaw(String subject, String status) throws SQLException {
        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             PreparedStatement insert = connection.prepareStatement(
                     "insert into users (user_id, brainid_sub, name, email, status, created_at, updated_at)"
                             + " values (?, ?, 'Raw', null, ?, now(), now())")) {
            insert.setObject(1, UUID.randomUUID());
            insert.setString(2, subject);
            insert.setString(3, status);
            insert.executeUpdate();
        }
    }

    private static long countOf(String subject) throws SQLException {
        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             PreparedStatement query = connection.prepareStatement(
                     "select count(*) from users where brainid_sub = ?")) {
            query.setString(1, subject);
            try (var resultSet = query.executeQuery()) {
                resultSet.next();
                return resultSet.getLong(1);
            }
        }
    }
}

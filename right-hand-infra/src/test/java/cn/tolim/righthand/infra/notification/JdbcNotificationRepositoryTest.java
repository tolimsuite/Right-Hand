package cn.tolim.righthand.infra.notification;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.notification.Notification;
import cn.tolim.righthand.domain.notification.NotificationType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class JdbcNotificationRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final String ADMIN_ROLE = "00000000-0000-0000-0000-0000000000a1";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;
    private static JdbcNotificationRepository repository;

    @BeforeAll
    static void migrateAndOpenClient() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        repository = new JdbcNotificationRepository(jdbc);
    }

    @BeforeEach
    void clearNotifications() {
        jdbc.sql("delete from notifications").update();
    }

    @Test
    void inboxMergesPersonalAndBroadcastRowsForTheRecipient() {
        String alice = uniqueSubject();
        String bob = uniqueSubject();
        Notification personal = notification(alice, "for alice", NOW);
        Notification broadcast = notification(null, "for everyone", NOW.plusSeconds(1));
        Notification other = notification(bob, "for bob", NOW.plusSeconds(2));
        repository.save(personal);
        repository.save(broadcast);
        repository.save(other);

        PageResponse<Notification> aliceInbox = repository.pageInbox(alice, false, PageRequest.of(0, 10));

        assertEquals(2, aliceInbox.total());
        assertEquals(List.of(broadcast.notificationId(), personal.notificationId()),
                aliceInbox.items().stream().map(Notification::notificationId).toList());
        assertTrue(aliceInbox.items().get(0).broadcast());
        assertNull(aliceInbox.items().get(0).readAt());
        assertEquals(2, repository.pageInbox(bob, false, PageRequest.of(0, 10)).total());
    }

    @Test
    void unreadInboxExcludesPersonalAndBroadcastRowsTheRecipientAlreadyRead() {
        String alice = uniqueSubject();
        String bob = uniqueSubject();
        Notification personal = notification(alice, "for alice", NOW);
        Notification broadcast = notification(null, "for everyone", NOW.plusSeconds(1));
        repository.save(personal);
        repository.save(broadcast);

        assertTrue(repository.markRead(alice, personal.notificationId(), NOW.plusSeconds(2)));
        assertTrue(repository.markRead(alice, broadcast.notificationId(), NOW.plusSeconds(3)));

        assertEquals(0, repository.pageInbox(alice, true, PageRequest.of(0, 10)).total());
        assertEquals(0, repository.countUnread(alice));
        assertEquals(1, repository.pageInbox(bob, true, PageRequest.of(0, 10)).total());
        assertEquals(1, repository.countUnread(bob));
        assertNull(repository.findForRecipient(bob, broadcast.notificationId()).orElseThrow().readAt());
    }

    @Test
    void markingTheSameRowReadTwiceKeepsTheFirstReadMarker() {
        String alice = uniqueSubject();
        Notification personal = notification(alice, "for alice", NOW);
        Notification broadcast = notification(null, "for everyone", NOW.plusSeconds(1));
        repository.save(personal);
        repository.save(broadcast);

        repository.markRead(alice, personal.notificationId(), NOW.plusSeconds(2));
        repository.markRead(alice, personal.notificationId(), NOW.plusSeconds(3));
        repository.markRead(alice, broadcast.notificationId(), NOW.plusSeconds(4));
        repository.markRead(alice, broadcast.notificationId(), NOW.plusSeconds(5));

        assertEquals(NOW.plusSeconds(2), repository.findForRecipient(alice, personal.notificationId())
                .orElseThrow().readAt());
        assertEquals(NOW.plusSeconds(4), repository.findForRecipient(alice, broadcast.notificationId())
                .orElseThrow().readAt());
        assertEquals(0, repository.countUnread(alice));
    }

    @Test
    void markingAMissingOrForeignRowReadFails() {
        String alice = uniqueSubject();
        String bob = uniqueSubject();
        Notification personal = notification(alice, "for alice", NOW);
        repository.save(personal);

        assertFalse(repository.markRead(bob, personal.notificationId(), NOW.plusSeconds(1)));
        assertFalse(repository.markRead(alice, Id.generate(), NOW.plusSeconds(1)));
        assertTrue(repository.findForRecipient(bob, personal.notificationId()).isEmpty());
    }

    @Test
    void administratorsPageEveryNotification() {
        repository.save(notification(uniqueSubject(), "personal", NOW));
        repository.save(notification(null, "broadcast", NOW.plusSeconds(1)));

        PageResponse<Notification> page = repository.pageAll(PageRequest.of(0, 10));

        assertEquals(2, page.total());
        assertEquals("broadcast", page.items().get(0).body());
        assertEquals("personal", page.items().get(1).body());
    }

    @Test
    void permissionRecipientsAreActiveUsersOnly() {
        String active = user("ACTIVE");
        String disabled = user("DISABLED");
        JdbcNotificationRecipients recipients = new JdbcNotificationRecipients(jdbc);

        List<String> subjects = recipients.subjectsWithPermission(PermissionCodes.APPROVAL_ADMIN);

        assertTrue(subjects.contains(active));
        assertFalse(subjects.contains(disabled));
    }

    private static Notification notification(String recipientSub, String body, Instant createdAt) {
        return new Notification(Id.generate(), recipientSub, NotificationType.ANNOUNCEMENT, "Title", body, null,
                null, null, createdAt);
    }

    private static String user(String status) {
        String subject = uniqueSubject();
        Id userId = Id.generate();
        jdbc.sql("""
                        insert into users (user_id, brainid_sub, name, email, status, created_at, updated_at)
                        values (:userId, :subject, :name, null, :status, :now, :now)
                        """)
                .param("userId", UUID.fromString(userId.value()))
                .param("subject", subject)
                .param("name", subject)
                .param("status", status)
                .param("now", NOW.atOffset(java.time.ZoneOffset.UTC))
                .update();
        jdbc.sql("""
                        insert into user_roles (user_id, role_id, granted_at)
                        values (:userId, :roleId, :now) on conflict do nothing
                        """)
                .param("userId", UUID.fromString(userId.value()))
                .param("roleId", UUID.fromString(ADMIN_ROLE))
                .param("now", NOW.atOffset(java.time.ZoneOffset.UTC))
                .update();
        return subject;
    }

    private static String uniqueSubject() {
        return "sub-" + UUID.randomUUID();
    }
}

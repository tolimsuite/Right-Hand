package cn.tolim.righthand.domain.notification;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final NotificationDraft DRAFT = new NotificationDraft(NotificationType.ANNOUNCEMENT, "Title",
            "Body", null, null);

    private final InMemoryNotificationRepository repository = new InMemoryNotificationRepository();
    private final StubNotificationRecipients recipients = new StubNotificationRecipients();
    private final NotificationService service = new NotificationService(repository, recipients,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void broadcastStoresASharedRowWithoutARecipient() {
        Notification notification = service.broadcast(DRAFT);

        assertNull(notification.recipientSub());
        assertTrue(notification.broadcast());
        assertEquals(NOW, notification.createdAt());
        assertEquals(notification, repository.store.get(notification.notificationId()));
    }

    @Test
    void notifyUserStoresAPersonalRow() {
        Notification notification = service.notifyUser("sub-1", DRAFT);

        assertEquals("sub-1", notification.recipientSub());
        assertFalse(notification.broadcast());
        assertEquals(notification, repository.store.get(notification.notificationId()));
    }

    @Test
    void notifyPermissionCreatesOneRowPerSubject() {
        recipients.subjects = List.of("sub-1", "sub-2");

        List<Notification> created = service.notifyPermission("approval.admin", DRAFT);

        assertEquals(2, created.size());
        assertEquals(2, repository.store.size());
        assertEquals(List.of("sub-1", "sub-2"), created.stream().map(Notification::recipientSub).toList());
    }

    @Test
    void notifyPermissionWithoutSubjectsCreatesNothing() {
        List<Notification> created = service.notifyPermission("approval.admin", DRAFT);

        assertEquals(List.of(), created);
        assertEquals(0, repository.store.size());
    }

    @Test
    void inboxPassesTheRecipientPageAndUnreadFilterToTheRepository() {
        service.notifyUser("sub-1", DRAFT);
        service.broadcast(DRAFT);

        PageResponse<Notification> found = service.inbox("sub-1", true, PageRequest.of(0, 10));

        assertEquals("sub-1", repository.inboxRecipient);
        assertTrue(repository.inboxUnreadOnly);
        assertEquals(2, found.total());
        assertEquals(2, found.items().size());
    }

    @Test
    void unreadCountCountsPersonalAndBroadcastRows() {
        service.notifyUser("sub-1", DRAFT);
        service.broadcast(DRAFT);

        assertEquals(2, service.unreadCount("sub-1"));
        assertEquals(1, service.unreadCount("sub-2"));
    }

    @Test
    void markReadReturnsTheRowWithItsReadMarker() {
        Notification notification = service.notifyUser("sub-1", DRAFT);

        Notification read = service.markRead("sub-1", notification.notificationId());

        assertEquals(NOW, read.readAt());
        assertEquals(NOW, repository.store.get(notification.notificationId()).readAt());
    }

    @Test
    void markReadOfAnUnknownOrForeignRowIsNotFound() {
        Notification notification = service.notifyUser("sub-1", DRAFT);

        BizException foreign = assertThrows(BizException.class,
                () -> service.markRead("sub-2", notification.notificationId()));
        BizException missing = assertThrows(BizException.class,
                () -> service.markRead("sub-1", Id.generate()));

        assertEquals(CommunalErrorCode.NOT_FOUND, foreign.errorCode());
        assertEquals(CommunalErrorCode.NOT_FOUND, missing.errorCode());
    }

    @Test
    void pageAllReturnsEveryRowForAdministrators() {
        service.notifyUser("sub-1", DRAFT);
        service.broadcast(DRAFT);

        PageResponse<Notification> page = service.pageAll(PageRequest.of(0, 10));

        assertEquals(2, page.total());
    }

    @Test
    void rejectsInvalidConstructionAndInputs() {
        assertThrows(BizException.class, () -> new NotificationService(null, recipients, Clock.systemUTC()));
        assertThrows(BizException.class, () -> new NotificationService(repository, null, Clock.systemUTC()));
        assertThrows(BizException.class, () -> new NotificationService(repository, recipients, null));
        assertThrows(BizException.class, () -> service.notifyUser(" ", DRAFT));
        assertThrows(BizException.class, () -> service.notifyUser("sub-1", null));
        assertThrows(BizException.class, () -> service.notifyPermission(" ", DRAFT));
        assertThrows(BizException.class, () -> service.broadcast(null));
        assertThrows(BizException.class, () -> service.inbox(" ", false, PageRequest.of(0, 10)));
        assertThrows(BizException.class, () -> service.inbox("sub-1", false, null));
        assertThrows(BizException.class, () -> service.pageAll(null));
        assertThrows(BizException.class, () -> service.unreadCount(" "));
        assertThrows(BizException.class, () -> service.markRead(" ", Id.generate()));
        assertThrows(BizException.class, () -> service.markRead("sub-1", null));
    }

    private static final class StubNotificationRecipients implements NotificationRecipients {

        private List<String> subjects = List.of();

        @Override
        public List<String> subjectsWithPermission(String permissionCode) {
            assertEquals("approval.admin", permissionCode);
            return subjects;
        }
    }

    private static final class InMemoryNotificationRepository implements NotificationRepository {

        private final Map<Id, Notification> store = new LinkedHashMap<>();
        private final Map<String, Map<Id, Instant>> broadcastReads = new HashMap<>();
        private String inboxRecipient;
        private boolean inboxUnreadOnly;

        @Override
        public void save(Notification notification) {
            store.put(notification.notificationId(), notification);
        }

        @Override
        public Optional<Notification> findForRecipient(String recipientSub, Id notificationId) {
            Notification notification = store.get(notificationId);
            if (notification == null || (!notification.broadcast()
                    && !recipientSub.equals(notification.recipientSub()))) {
                return Optional.empty();
            }
            return Optional.of(readState(recipientSub, notification));
        }

        @Override
        public PageResponse<Notification> pageInbox(String recipientSub, boolean unreadOnly, PageRequest page) {
            inboxRecipient = recipientSub;
            inboxUnreadOnly = unreadOnly;
            List<Notification> items = store.values().stream()
                    .filter(notification -> notification.broadcast() || recipientSub.equals(notification.recipientSub()))
                    .map(notification -> readState(recipientSub, notification))
                    .filter(notification -> !unreadOnly || notification.readAt() == null)
                    .toList();
            return PageResponse.of(items, items.size(), page);
        }

        @Override
        public PageResponse<Notification> pageAll(PageRequest page) {
            List<Notification> items = new ArrayList<>(store.values());
            return PageResponse.of(items, items.size(), page);
        }

        @Override
        public boolean markRead(String recipientSub, Id notificationId, Instant readAt) {
            Optional<Notification> found = findForRecipient(recipientSub, notificationId);
            if (found.isEmpty()) {
                return false;
            }
            Notification notification = found.get();
            if (notification.broadcast()) {
                broadcastReads.computeIfAbsent(recipientSub, key -> new HashMap<>()).put(notificationId, readAt);
            } else {
                store.put(notificationId, new Notification(notification.notificationId(), notification.recipientSub(),
                        notification.type(), notification.title(), notification.body(), notification.refType(),
                        notification.refId(), readAt, notification.createdAt()));
            }
            return true;
        }

        @Override
        public long countUnread(String recipientSub) {
            return store.values().stream()
                    .filter(notification -> notification.broadcast() || recipientSub.equals(notification.recipientSub()))
                    .map(notification -> readState(recipientSub, notification))
                    .filter(notification -> notification.readAt() == null)
                    .count();
        }

        private Notification readState(String recipientSub, Notification notification) {
            if (!notification.broadcast() || notification.readAt() != null) {
                return notification;
            }
            Instant readAt = broadcastReads.getOrDefault(recipientSub, Map.of()).get(notification.notificationId());
            if (readAt == null) {
                return notification;
            }
            return new Notification(notification.notificationId(), notification.recipientSub(), notification.type(),
                    notification.title(), notification.body(), notification.refType(), notification.refId(), readAt,
                    notification.createdAt());
        }
    }
}

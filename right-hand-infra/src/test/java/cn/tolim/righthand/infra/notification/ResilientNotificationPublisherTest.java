package cn.tolim.righthand.infra.notification;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.notification.Notification;
import cn.tolim.righthand.domain.notification.NotificationDraft;
import cn.tolim.righthand.domain.notification.NotificationRecipients;
import cn.tolim.righthand.domain.notification.NotificationRepository;
import cn.tolim.righthand.domain.notification.NotificationService;
import cn.tolim.righthand.domain.notification.NotificationType;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ResilientNotificationPublisherTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final NotificationDraft DRAFT = new NotificationDraft(NotificationType.ANNOUNCEMENT, "Title",
            "Body", null, null);

    @Test
    void deliversNotificationsWhenTheRepositoryWorks() {
        RecordingRepository repository = new RecordingRepository();
        ResilientNotificationPublisher publisher = publisher(repository, List.of("sub-1"));

        publisher.notifyUser("sub-1", DRAFT);
        publisher.notifyPermission("approval.admin", DRAFT);
        publisher.broadcast(DRAFT);

        assertEquals(3, repository.store.size());
        assertEquals(Arrays.asList("sub-1", "sub-1", null),
                repository.store.values().stream().map(Notification::recipientSub).toList());
    }

    @Test
    void aFailingDeliveryDoesNotFailTheCaller() {
        RecordingRepository repository = new RecordingRepository();
        repository.failure = new IllegalStateException("database down");
        ResilientNotificationPublisher publisher = publisher(repository, List.of("sub-1"));

        publisher.notifyUser("sub-1", DRAFT);
        publisher.notifyPermission("approval.admin", DRAFT);
        publisher.broadcast(DRAFT);

        assertEquals(0, repository.store.size());
    }

    @Test
    void rejectsInvalidConstruction() {
        assertThrows(RuntimeException.class, () -> new ResilientNotificationPublisher(null));
    }

    private static ResilientNotificationPublisher publisher(RecordingRepository repository,
                                                            List<String> subjects) {
        NotificationRecipients recipients = permissionCode -> subjects;
        return new ResilientNotificationPublisher(new NotificationService(repository, recipients,
                Clock.fixed(NOW, ZoneOffset.UTC)));
    }

    private static final class RecordingRepository implements NotificationRepository {

        private final Map<Id, Notification> store = new LinkedHashMap<>();
        private RuntimeException failure;

        @Override
        public void save(Notification notification) {
            if (failure != null) {
                throw failure;
            }
            store.put(notification.notificationId(), notification);
        }

        @Override
        public Optional<Notification> findForRecipient(String recipientSub, Id notificationId) {
            return Optional.ofNullable(store.get(notificationId));
        }

        @Override
        public PageResponse<Notification> pageInbox(String recipientSub, boolean unreadOnly, PageRequest page) {
            return PageResponse.of(new ArrayList<>(store.values()), store.size(), page);
        }

        @Override
        public PageResponse<Notification> pageAll(PageRequest page) {
            return PageResponse.of(new ArrayList<>(store.values()), store.size(), page);
        }

        @Override
        public boolean markRead(String recipientSub, Id notificationId, Instant readAt) {
            return false;
        }

        @Override
        public long countUnread(String recipientSub) {
            return store.size();
        }
    }
}

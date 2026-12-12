package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.notification.Notification;
import cn.tolim.righthand.domain.notification.NotificationRecipients;
import cn.tolim.righthand.domain.notification.NotificationRepository;
import cn.tolim.righthand.domain.notification.NotificationService;
import cn.tolim.righthand.domain.notification.NotificationType;
import cn.tolim.righthand.request.web.ApiRoutes;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final UsernamePasswordAuthenticationToken ALICE =
            new UsernamePasswordAuthenticationToken("sub-alice", "n/a");

    private final InMemoryNotificationRepository repository = new InMemoryNotificationRepository();
    private final NotificationRecipients recipients = permissionCode -> List.of();
    private final NotificationService notifications = new NotificationService(repository, recipients,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new NotificationController(notifications))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void listsTheInboxWithPersonalAndBroadcastNotifications() throws Exception {
        Notification personal = repository.personal("sub-alice", "for alice", NOW);
        Notification broadcast = repository.broadcast("for everyone", NOW.plusSeconds(1));
        repository.personal("sub-bob", "for bob", NOW.plusSeconds(2));

        mockMvc.perform(get(ApiRoutes.NOTIFICATIONS).principal(ALICE)
                        .param("page", "0").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].notificationId").value(broadcast.notificationId().value()))
                .andExpect(jsonPath("$.items[0].broadcast").value(true))
                .andExpect(jsonPath("$.items[0].recipientSub").doesNotExist())
                .andExpect(jsonPath("$.items[1].notificationId").value(personal.notificationId().value()))
                .andExpect(jsonPath("$.items[1].type").value("ANNOUNCEMENT"))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void filtersTheInboxToUnreadNotifications() throws Exception {
        Notification read = repository.personal("sub-alice", "already read", NOW);
        repository.markRead("sub-alice", read.notificationId(), NOW.plusSeconds(1));

        mockMvc.perform(get(ApiRoutes.NOTIFICATIONS).principal(ALICE).param("unread", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        assertTrue(repository.lastUnreadOnly);
    }

    @Test
    void reportsTheUnreadCount() throws Exception {
        repository.personal("sub-alice", "unread one", NOW);
        repository.personal("sub-alice", "unread two", NOW.plusSeconds(1));
        repository.broadcast("broadcast", NOW.plusSeconds(2));
        repository.personal("sub-bob", "for bob", NOW.plusSeconds(3));

        mockMvc.perform(get(ApiRoutes.NOTIFICATIONS_UNREAD_COUNT).principal(ALICE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3));
    }

    @Test
    void marksANotificationRead() throws Exception {
        Notification personal = repository.personal("sub-alice", "for alice", NOW);

        mockMvc.perform(post(ApiRoutes.NOTIFICATIONS + "/" + personal.notificationId().value() + "/read")
                        .principal(ALICE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notificationId").value(personal.notificationId().value()))
                .andExpect(jsonPath("$.readAt").value(NOW.toString()));

        assertNotNull(repository.readAtOf("sub-alice", personal.notificationId()));
    }

    @Test
    void marksABroadcastReadForTheCurrentUserOnly() throws Exception {
        Notification broadcast = repository.broadcast("for everyone", NOW);

        mockMvc.perform(post(ApiRoutes.NOTIFICATIONS + "/" + broadcast.notificationId().value() + "/read")
                        .principal(ALICE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readAt").value(NOW.toString()));

        assertEquals(0, repository.countUnread("sub-alice"));
        assertEquals(1, repository.countUnread("sub-bob"));
    }

    @Test
    void markingAnUnknownNotificationReadIsNotFound() throws Exception {
        mockMvc.perform(post(ApiRoutes.NOTIFICATIONS + "/" + Id.generate().value() + "/read").principal(ALICE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void rejectsABadPageParameter() throws Exception {
        mockMvc.perform(get(ApiRoutes.NOTIFICATIONS).principal(ALICE).param("page", "first"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsAnUnauthenticatedCall() throws Exception {
        mockMvc.perform(get(ApiRoutes.NOTIFICATIONS))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));
    }

    private static final class InMemoryNotificationRepository implements NotificationRepository {

        private final Map<Id, Notification> store = new LinkedHashMap<>();
        private final Map<String, Map<Id, Instant>> broadcastReads = new LinkedHashMap<>();
        private boolean lastUnreadOnly;

        Notification personal(String recipientSub, String body, Instant createdAt) {
            Notification notification = new Notification(Id.generate(), recipientSub, NotificationType.ANNOUNCEMENT,
                    "Title", body, null, null, null, createdAt);
            store.put(notification.notificationId(), notification);
            return notification;
        }

        Notification broadcast(String body, Instant createdAt) {
            Notification notification = new Notification(Id.generate(), null, NotificationType.ANNOUNCEMENT,
                    "Title", body, null, null, null, createdAt);
            store.put(notification.notificationId(), notification);
            return notification;
        }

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
            lastUnreadOnly = unreadOnly;
            List<Notification> items = store.values().stream()
                    .filter(notification -> notification.broadcast()
                            || recipientSub.equals(notification.recipientSub()))
                    .map(notification -> readState(recipientSub, notification))
                    .filter(notification -> !unreadOnly || notification.readAt() == null)
                    .sorted(Comparator.comparing(Notification::createdAt).reversed())
                    .toList();
            return PageResponse.of(items, items.size(), page);
        }

        @Override
        public PageResponse<Notification> pageAll(PageRequest page) {
            List<Notification> items = store.values().stream()
                    .sorted(Comparator.comparing(Notification::createdAt).reversed())
                    .toList();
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
                broadcastReads.computeIfAbsent(recipientSub, key -> new LinkedHashMap<>()).put(notificationId, readAt);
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
                    .filter(notification -> notification.broadcast()
                            || recipientSub.equals(notification.recipientSub()))
                    .map(notification -> readState(recipientSub, notification))
                    .filter(notification -> notification.readAt() == null)
                    .count();
        }

        Instant readAtOf(String recipientSub, Id notificationId) {
            return findForRecipient(recipientSub, notificationId).orElseThrow().readAt();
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

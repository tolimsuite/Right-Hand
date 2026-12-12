package cn.tolim.righthand.mgt.web;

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
import org.springframework.http.MediaType;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationAdminControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    private final InMemoryNotificationRepository repository = new InMemoryNotificationRepository();
    private final NotificationRecipients recipients = permissionCode -> List.of();
    private final NotificationService notifications = new NotificationService(repository, recipients,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new NotificationAdminController(notifications))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void broadcastCreatesAStoredAnnouncementForEveryUser() throws Exception {
        mockMvc.perform(post(ApiRoutes.NOTIFICATIONS_BROADCAST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Maintenance", "body": "Canvas maintenance tonight",
                                 "refType": "announcement", "refId": "maint-1"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.broadcast").value(true))
                .andExpect(jsonPath("$.recipientSub").doesNotExist())
                .andExpect(jsonPath("$.type").value("ANNOUNCEMENT"))
                .andExpect(jsonPath("$.title").value("Maintenance"))
                .andExpect(jsonPath("$.refType").value("announcement"))
                .andExpect(jsonPath("$.refId").value("maint-1"))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()));

        assertEquals(1, repository.store.size());
        assertNull(repository.store.values().iterator().next().recipientSub());
    }

    @Test
    void broadcastRejectsABlankTitle() throws Exception {
        mockMvc.perform(post(ApiRoutes.NOTIFICATIONS_BROADCAST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": " ", "body": "Body"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(0, repository.store.size());
    }

    @Test
    void broadcastRejectsAHalfReference() throws Exception {
        mockMvc.perform(post(ApiRoutes.NOTIFICATIONS_BROADCAST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Maintenance", "body": "Body", "refType": "announcement"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(0, repository.store.size());
    }

    @Test
    void listsEveryNotification() throws Exception {
        repository.save(new Notification(Id.generate(), null, NotificationType.ANNOUNCEMENT, "Title",
                "broadcast", null, null, null, NOW));
        repository.save(new Notification(Id.generate(), "sub-alice", NotificationType.ANNOUNCEMENT, "Title",
                "personal", null, null, null, NOW.plusSeconds(1)));

        mockMvc.perform(get(ApiRoutes.ADMIN_NOTIFICATIONS).param("page", "0").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].body").value("personal"))
                .andExpect(jsonPath("$.items[1].body").value("broadcast"))
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void rejectsABadPageParameter() throws Exception {
        mockMvc.perform(get(ApiRoutes.ADMIN_NOTIFICATIONS).param("size", "lots"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private static final class InMemoryNotificationRepository implements NotificationRepository {

        private final Map<Id, Notification> store = new LinkedHashMap<>();

        @Override
        public void save(Notification notification) {
            store.put(notification.notificationId(), notification);
        }

        @Override
        public Optional<Notification> findForRecipient(String recipientSub, Id notificationId) {
            return Optional.ofNullable(store.get(notificationId));
        }

        @Override
        public PageResponse<Notification> pageInbox(String recipientSub, boolean unreadOnly, PageRequest page) {
            throw new AssertionError("pageInbox must not be called");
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
            throw new AssertionError("markRead must not be called");
        }

        @Override
        public long countUnread(String recipientSub) {
            throw new AssertionError("countUnread must not be called");
        }
    }
}

package cn.tolim.righthand.infra.notification;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.notification.Notification;
import cn.tolim.righthand.domain.notification.NotificationRepository;
import cn.tolim.righthand.domain.notification.NotificationType;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcNotificationRepository implements NotificationRepository {

    private static final String COLUMNS = "n.notification_id, n.recipient_sub, n.notification_type, n.title, n.body,"
            + " n.ref_type, n.ref_id, coalesce(n.read_at, r.read_at) as read_at, n.created_at";
    private static final String JOINS = " from notifications n left join notification_receipts r"
            + " on r.notification_id = n.notification_id and r.recipient_sub = :recipientSub";
    private static final String VISIBLE = " (n.recipient_sub = :recipientSub or n.recipient_sub is null)";
    private static final String UNREAD = " and n.read_at is null and r.read_at is null";

    private final JdbcClient jdbc;

    public JdbcNotificationRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void save(Notification notification) {
        Validate.notNull(notification, "notification");
        jdbc.sql("""
                        insert into notifications (notification_id, recipient_sub, notification_type, title, body,
                                                   ref_type, ref_id, read_at, created_at)
                        values (:notificationId, :recipientSub, :notificationType, :title, :body,
                                :refType, :refId, :readAt, :createdAt)
                        """)
                .param("notificationId", UUID.fromString(notification.notificationId().value()))
                .param("recipientSub", notification.recipientSub())
                .param("notificationType", notification.type().name())
                .param("title", notification.title())
                .param("body", notification.body())
                .param("refType", notification.refType())
                .param("refId", notification.refId())
                .param("readAt", toOffset(notification.readAt()))
                .param("createdAt", notification.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<Notification> findForRecipient(String recipientSub, Id notificationId) {
        Validate.notBlank(recipientSub, "recipientSub");
        Validate.notNull(notificationId, "notificationId");
        return jdbc.sql("select " + COLUMNS + JOINS + " where n.notification_id = :notificationId and " + VISIBLE)
                .param("recipientSub", recipientSub)
                .param("notificationId", UUID.fromString(notificationId.value()))
                .query(JdbcNotificationRepository::mapRow)
                .optional();
    }

    @Override
    public PageResponse<Notification> pageInbox(String recipientSub, boolean unreadOnly, PageRequest page) {
        Validate.notBlank(recipientSub, "recipientSub");
        Validate.notNull(page, "page");
        String where = " where " + VISIBLE + (unreadOnly ? UNREAD : "");
        List<Notification> items = jdbc.sql("select " + COLUMNS + JOINS + where
                        + " order by n.created_at desc, n.notification_id desc limit :limit offset :offset")
                .param("recipientSub", recipientSub)
                .param("limit", page.size())
                .param("offset", page.offset())
                .query(JdbcNotificationRepository::mapRow)
                .list();
        Long total = jdbc.sql("select count(*)" + JOINS + where)
                .param("recipientSub", recipientSub)
                .query(Long.class)
                .single();
        return PageResponse.of(items, total, page);
    }

    @Override
    public PageResponse<Notification> pageAll(PageRequest page) {
        Validate.notNull(page, "page");
        List<Notification> items = jdbc.sql("""
                        select notification_id, recipient_sub, notification_type, title, body,
                               ref_type, ref_id, read_at, created_at
                        from notifications
                        order by created_at desc, notification_id desc limit :limit offset :offset
                        """)
                .param("limit", page.size())
                .param("offset", page.offset())
                .query(JdbcNotificationRepository::mapRow)
                .list();
        Long total = jdbc.sql("select count(*) from notifications").query(Long.class).single();
        return PageResponse.of(items, total, page);
    }

    @Override
    public boolean markRead(String recipientSub, Id notificationId, Instant readAt) {
        Validate.notBlank(recipientSub, "recipientSub");
        Validate.notNull(notificationId, "notificationId");
        Validate.notNull(readAt, "readAt");
        Optional<Notification> found = findForRecipient(recipientSub, notificationId);
        if (found.isEmpty()) {
            return false;
        }
        // A broadcast row is shared by every user, so its read state is tracked per recipient instead of on the row.
        if (found.get().broadcast()) {
            jdbc.sql("""
                            insert into notification_receipts (notification_id, recipient_sub, read_at)
                            values (:notificationId, :recipientSub, :readAt)
                            on conflict (notification_id, recipient_sub) do nothing
                            """)
                    .param("notificationId", UUID.fromString(notificationId.value()))
                    .param("recipientSub", recipientSub)
                    .param("readAt", readAt.atOffset(ZoneOffset.UTC))
                    .update();
        } else {
            jdbc.sql("""
                            update notifications set read_at = :readAt
                            where notification_id = :notificationId and recipient_sub = :recipientSub
                              and read_at is null
                            """)
                    .param("notificationId", UUID.fromString(notificationId.value()))
                    .param("recipientSub", recipientSub)
                    .param("readAt", readAt.atOffset(ZoneOffset.UTC))
                    .update();
        }
        return true;
    }

    @Override
    public long countUnread(String recipientSub) {
        Validate.notBlank(recipientSub, "recipientSub");
        Long count = jdbc.sql("select count(*)" + JOINS + " where " + VISIBLE + UNREAD)
                .param("recipientSub", recipientSub)
                .query(Long.class)
                .single();
        return count;
    }

    private static Notification mapRow(ResultSet resultSet, int rowNumber) throws SQLException {
        return new Notification(
                Id.of(resultSet.getString("notification_id")),
                resultSet.getString("recipient_sub"),
                NotificationType.valueOf(resultSet.getString("notification_type")),
                resultSet.getString("title"),
                resultSet.getString("body"),
                resultSet.getString("ref_type"),
                resultSet.getString("ref_id"),
                instantOf(resultSet, "read_at"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant instantOf(ResultSet resultSet, String column) throws SQLException {
        OffsetDateTime value = resultSet.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}

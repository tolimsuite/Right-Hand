package cn.tolim.righthand.domain.notification;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;

import java.time.Instant;
import java.util.Optional;

public interface NotificationRepository {

    void save(Notification notification);

    Optional<Notification> findForRecipient(String recipientSub, Id notificationId);

    PageResponse<Notification> pageInbox(String recipientSub, boolean unreadOnly, PageRequest page);

    PageResponse<Notification> pageAll(PageRequest page);

    boolean markRead(String recipientSub, Id notificationId, Instant readAt);

    long countUnread(String recipientSub);
}

package cn.tolim.righthand.domain.notification;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Clock;
import java.util.List;

public final class NotificationService {

    private final NotificationRepository repository;
    private final NotificationRecipients recipients;
    private final Clock clock;

    public NotificationService(NotificationRepository repository, NotificationRecipients recipients, Clock clock) {
        this.repository = Validate.notNull(repository, "repository");
        this.recipients = Validate.notNull(recipients, "recipients");
        this.clock = Validate.notNull(clock, "clock");
    }

    public Notification broadcast(NotificationDraft draft) {
        Validate.notNull(draft, "draft");
        return save(null, draft);
    }

    public Notification notifyUser(String recipientSub, NotificationDraft draft) {
        Validate.notBlank(recipientSub, "recipientSub");
        Validate.notNull(draft, "draft");
        return save(recipientSub, draft);
    }

    public List<Notification> notifyPermission(String permissionCode, NotificationDraft draft) {
        Validate.notBlank(permissionCode, "permissionCode");
        Validate.notNull(draft, "draft");
        return recipients.subjectsWithPermission(permissionCode).stream()
                .map(subject -> save(subject, draft))
                .toList();
    }

    public PageResponse<Notification> inbox(String recipientSub, boolean unreadOnly, PageRequest page) {
        Validate.notBlank(recipientSub, "recipientSub");
        Validate.notNull(page, "page");
        return repository.pageInbox(recipientSub, unreadOnly, page);
    }

    public PageResponse<Notification> pageAll(PageRequest page) {
        Validate.notNull(page, "page");
        return repository.pageAll(page);
    }

    public long unreadCount(String recipientSub) {
        Validate.notBlank(recipientSub, "recipientSub");
        return repository.countUnread(recipientSub);
    }

    public Notification markRead(String recipientSub, Id notificationId) {
        Validate.notBlank(recipientSub, "recipientSub");
        Validate.notNull(notificationId, "notificationId");
        if (!repository.markRead(recipientSub, notificationId, clock.instant())) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, notificationId.value());
        }
        return repository.findForRecipient(recipientSub, notificationId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, notificationId.value()));
    }

    private Notification save(String recipientSub, NotificationDraft draft) {
        Notification notification = new Notification(Id.generate(), recipientSub, draft.type(), draft.title(),
                draft.body(), draft.refType(), draft.refId(), null, clock.instant());
        repository.save(notification);
        return notification;
    }
}

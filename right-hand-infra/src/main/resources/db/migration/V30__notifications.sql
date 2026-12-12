create table notifications (
    notification_id uuid primary key,
    recipient_sub text,
    notification_type text not null,
    title text not null,
    body text not null,
    ref_type text,
    ref_id text,
    read_at timestamptz,
    created_at timestamptz not null
);

create index idx_notifications_recipient_created_at on notifications (recipient_sub, created_at desc);

create index idx_notifications_recipient_unread on notifications (recipient_sub) where read_at is null;

create table notification_receipts (
    notification_id uuid not null,
    recipient_sub text not null,
    read_at timestamptz not null,
    primary key (notification_id, recipient_sub),
    constraint fk_notification_receipts_notification foreign key (notification_id)
        references notifications (notification_id) on delete cascade
);

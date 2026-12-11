alter table media_assets add column deleted_at timestamptz;

create index idx_media_assets_deleted_at on media_assets (deleted_at);

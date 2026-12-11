create table tasks (
    task_id uuid primary key,
    canvas_id uuid not null,
    canvas_version bigint not null,
    prompt text not null,
    options jsonb not null default '{}'::jsonb,
    status text not null,
    failure_code text,
    failure_message text,
    checkpoint jsonb,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint chk_tasks_canvas_version check (canvas_version >= 0),
    constraint chk_tasks_status check (status in ('PENDING', 'RUNNING', 'RETRYING', 'SUCCEEDED', 'FAILED')),
    constraint chk_tasks_failure check ((status = 'FAILED') = (failure_code is not null))
);

create index idx_tasks_canvas_id on tasks (canvas_id);

create index idx_tasks_status on tasks (status);

create index idx_tasks_created_at on tasks (created_at);

create table mutation_receipts (
    canvas_id uuid not null,
    idempotency_key text not null,
    operation_id uuid not null,
    task_id uuid,
    applied_at timestamptz not null,
    primary key (canvas_id, idempotency_key)
);

create index idx_mutation_receipts_operation_id on mutation_receipts (operation_id);

create index idx_mutation_receipts_task_id on mutation_receipts (task_id);

create table channels (
    channel_id uuid primary key,
    name text not null,
    enabled boolean not null default true,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint uq_channels_name unique (name)
);

create table channel_models (
    channel_model_id uuid primary key,
    channel_id uuid not null,
    model_id text not null,
    capability text not null,
    base_url text,
    api_key_ciphertext text,
    price_profile jsonb not null default '{}'::jsonb,
    attributes jsonb not null default '{}'::jsonb,
    priority integer not null default 0,
    enabled boolean not null default true,
    constraint chk_channel_models_capability check (capability in ('llm', 'image', 'video', 'embedding')),
    constraint uq_channel_models_channel_model unique (channel_id, model_id),
    constraint fk_channel_models_channel foreign key (channel_id) references channels (channel_id)
);

create index idx_channel_models_capability on channel_models (capability);

create index idx_channel_models_enabled on channel_models (enabled);

create table media_assets (
    asset_id uuid primary key,
    task_id uuid,
    canvas_id uuid,
    uri text not null,
    mime_type text not null,
    size_bytes bigint not null,
    width integer,
    height integer,
    duration_ms bigint,
    sha256 character(64),
    created_at timestamptz not null,
    constraint chk_media_assets_size check (size_bytes >= 0),
    constraint chk_media_assets_sha256 check (sha256 is null or sha256 ~ '^[a-f0-9]{64}$')
);

create index idx_media_assets_task_id on media_assets (task_id);

create index idx_media_assets_canvas_id on media_assets (canvas_id);

create index idx_media_assets_sha256 on media_assets (sha256);

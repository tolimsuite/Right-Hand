create table channel_invocations (
    id uuid primary key,
    channel_name text not null,
    model_id text not null,
    capability text not null,
    task_id uuid,
    success boolean not null,
    latency_ms bigint not null,
    error_code text,
    created_at timestamptz not null,
    constraint chk_channel_invocations_capability
        check (capability in ('llm', 'image', 'video', 'audio', 'embedding')),
    constraint chk_channel_invocations_latency check (latency_ms >= 0),
    constraint chk_channel_invocations_error_code
        check ((success and error_code is null) or (not success and error_code is not null)),
    constraint fk_channel_invocations_task foreign key (task_id) references tasks (task_id) on delete set null
);

create index idx_channel_invocations_channel_created_at on channel_invocations (channel_name, created_at);

create index idx_channel_invocations_task_id on channel_invocations (task_id);

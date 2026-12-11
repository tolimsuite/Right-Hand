create table canvas_snapshots (
    snapshot_id uuid primary key,
    canvas_id uuid not null,
    version bigint not null,
    state jsonb not null,
    taken_at timestamptz not null,
    constraint chk_canvas_snapshots_version check (version >= 0)
);

create index idx_canvas_snapshots_canvas_taken on canvas_snapshots (canvas_id, taken_at desc);

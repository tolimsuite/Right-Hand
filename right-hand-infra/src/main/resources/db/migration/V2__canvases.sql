create table canvases (
    canvas_id uuid primary key,
    version bigint not null,
    nodes jsonb not null default '[]'::jsonb,
    edges jsonb not null default '[]'::jsonb,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint chk_canvases_version check (version >= 0)
);

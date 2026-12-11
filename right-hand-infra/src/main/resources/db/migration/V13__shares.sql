create table canvas_shares (
    share_id uuid primary key,
    canvas_id uuid not null,
    token text not null,
    created_at timestamptz not null,
    expires_at timestamptz,
    constraint uq_canvas_shares_token unique (token)
);

create index idx_canvas_shares_canvas_id on canvas_shares (canvas_id);

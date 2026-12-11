alter table canvases add column title text;

alter table canvases add column viewport jsonb not null default '{"x":0,"y":0,"zoom":1}'::jsonb;

alter table mutation_receipts add column digest character(64);

alter table mutation_receipts add column result jsonb;

alter table mutation_receipts add column base_revision bigint;

alter table mutation_receipts add constraint chk_mutation_receipts_digest
    check (digest is null or digest ~ '^[a-f0-9]{64}$');

create table canvas_edit_leases (
    canvas_id uuid not null,
    node_id uuid not null,
    holder text not null,
    expires_at timestamptz not null,
    primary key (canvas_id, node_id),
    constraint fk_canvas_edit_leases_canvas foreign key (canvas_id) references canvases (canvas_id)
        on delete cascade
);

create index idx_canvas_edit_leases_expires_at on canvas_edit_leases (expires_at);

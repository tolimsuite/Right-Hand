create table users (
    user_id uuid primary key,
    brainid_sub text not null,
    name text not null,
    email text,
    status text not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint uq_users_brainid_sub unique (brainid_sub),
    constraint chk_users_status check (status in ('ACTIVE', 'DISABLED'))
);

create index idx_users_created_at on users (created_at);

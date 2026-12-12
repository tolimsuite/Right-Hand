create table roles (
    role_id uuid primary key,
    code text not null,
    name text not null,
    created_at timestamptz not null,
    constraint uq_roles_code unique (code)
);

create table permissions (
    permission_code text primary key,
    name text not null
);

create table user_roles (
    user_id uuid not null,
    role_id uuid not null,
    granted_at timestamptz not null,
    primary key (user_id, role_id),
    constraint fk_user_roles_user foreign key (user_id) references users (user_id) on delete cascade,
    constraint fk_user_roles_role foreign key (role_id) references roles (role_id) on delete cascade
);

create index idx_user_roles_role_id on user_roles (role_id);

create table role_permissions (
    role_id uuid not null,
    permission_code text not null,
    primary key (role_id, permission_code),
    constraint fk_role_permissions_role foreign key (role_id) references roles (role_id) on delete cascade,
    constraint fk_role_permissions_permission foreign key (permission_code) references permissions (permission_code) on delete cascade
);

create index idx_role_permissions_permission_code on role_permissions (permission_code);

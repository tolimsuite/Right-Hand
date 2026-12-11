create table wallets (
    wallet_id uuid primary key,
    currency text not null,
    balance_minor bigint not null,
    updated_at timestamptz not null,
    constraint chk_wallets_balance check (balance_minor >= 0)
);

create table wallet_ledger (
    ledger_id uuid primary key,
    wallet_id uuid not null,
    task_id uuid not null,
    amount_minor bigint not null,
    currency text not null,
    state text not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint chk_wallet_ledger_amount check (amount_minor >= 0),
    constraint chk_wallet_ledger_state check (state in ('RESERVED', 'SETTLED', 'RELEASED')),
    constraint uq_wallet_ledger_task unique (task_id),
    constraint fk_wallet_ledger_wallet foreign key (wallet_id) references wallets (wallet_id)
);

create index idx_wallet_ledger_state on wallet_ledger (state);

create index idx_wallet_ledger_wallet on wallet_ledger (wallet_id);

create table audit_events (
    event_id uuid primary key,
    code text not null,
    actor_id text,
    occurred_at timestamptz not null,
    details jsonb not null default '{}'::jsonb
);

create index idx_audit_events_occurred_at on audit_events (occurred_at);

create index idx_audit_events_code on audit_events (code);

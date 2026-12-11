create table wallet_credits (
    credit_id uuid primary key,
    wallet_id uuid not null,
    amount_minor bigint not null,
    currency text not null,
    reference text not null,
    created_at timestamptz not null,
    constraint chk_wallet_credits_amount check (amount_minor > 0),
    constraint uq_wallet_credits_reference unique (reference),
    constraint fk_wallet_credits_wallet foreign key (wallet_id) references wallets (wallet_id)
);

create index idx_wallet_credits_wallet on wallet_credits (wallet_id);

create table agent_approvals (
    approval_id uuid primary key,
    task_id uuid not null,
    operations_hash char(64) not null,
    status text not null,
    requested_at timestamptz not null,
    decided_at timestamptz,
    decided_by text,
    constraint chk_agent_approvals_operations_hash check (operations_hash ~ '^[0-9a-f]{64}$'),
    constraint chk_agent_approvals_status check (status in ('PENDING', 'APPROVED', 'REJECTED')),
    constraint chk_agent_approvals_decision check (
        (status = 'PENDING' and decided_at is null and decided_by is null)
        or (status in ('APPROVED', 'REJECTED') and decided_at is not null and decided_by is not null)
    ),
    constraint uq_agent_approvals_task_hash unique (task_id, operations_hash)
);

create index idx_agent_approvals_status on agent_approvals (status);

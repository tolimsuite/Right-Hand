create table billing_limits (
    limit_id uuid primary key,
    wallet_id uuid not null,
    period text not null,
    amount numeric(18, 2) not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint chk_billing_limits_period check (period in ('DAILY', 'WEEKLY', 'MONTHLY')),
    constraint chk_billing_limits_amount check (amount > 0),
    constraint uq_billing_limits_wallet_period unique (wallet_id, period),
    constraint fk_billing_limits_wallet foreign key (wallet_id) references wallets (wallet_id)
);

create index idx_billing_limits_wallet_id on billing_limits (wallet_id);

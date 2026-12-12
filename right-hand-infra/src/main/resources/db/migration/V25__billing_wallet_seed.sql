insert into wallets (wallet_id, currency, balance_minor, updated_at)
values ('00000000-0000-0000-0000-000000000001', 'CNY', 0, '2026-12-01 00:00:00+00')
on conflict (wallet_id) do nothing;

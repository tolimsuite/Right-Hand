alter table wallet_ledger add column request_hash text;

alter table wallet_ledger add constraint uq_wallet_ledger_request_hash unique (request_hash);
